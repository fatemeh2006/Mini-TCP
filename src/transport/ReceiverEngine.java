package transport;
import model.FileMetadata;
import model.IntegrityReport;
import model.Packet;
import model.TransferMode;
import net.BoundedReceiveBuffer;
import net.UnreliableChannel;
import net.UnreliableChannel.ReceivedDatagram;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.TreeMap;
public class ReceiverEngine {
    public record ReceiveResult(IntegrityReport report, UnreliableChannel.ReceivedDatagram finPacket) {}
    static final int DEFAULT_RWND_BYTES = 1 << 20;
    static final int POLL_MS = 50;
    static final long IDLE_TIMEOUT_MS = 30_000;
    public ReceiveResult receiveFile(
            FileMetadata metadata,
            int expectedFirstSeq,
            UnreliableChannel channel,
            Path outputFilePath,
            BoundedReceiveBuffer flowBuffer,
            Packet metaAck
    ) throws Exception {
        long totalSegs = (metadata.fileSizeBytes() + Packet.DEFAULT_MSS - 1) / Packet.DEFAULT_MSS;
        ReceivedDatagram fin;
        long unique;
        try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(outputFilePath))) {
            Run run = new Run(metadata.mode(), expectedFirstSeq, channel, os, flowBuffer);
            run.metaAck = metaAck;
            fin = run.loop();
            run.finish();
            unique = run.uniqueSegments;
        }
        IntegrityReport report = new IntegrityReport(
                Files.size(outputFilePath),
                (int) Math.max(0, totalSegs - unique),
                sha256Hex(outputFilePath));
        return new ReceiveResult(report, fin);
    }
    private static final class Run {
        final TransferMode mode;
        final UnreliableChannel channel;
        final OutputStream os;
        final BoundedReceiveBuffer flowBuffer;
        int expected;
        final ReorderBuffer reorder;
        final TreeMap<Integer, byte[]> rawSegments;
        long uniqueSegments = 0;
        long pendingInFlowBuffer = 0;
        Packet metaAck;
        final int base;
        Run(TransferMode mode, int firstSeq, UnreliableChannel channel, OutputStream os, BoundedReceiveBuffer fb) {
            this.mode = mode;
            this.channel = channel;
            this.os = os;
            this.flowBuffer = fb;
            this.expected = firstSeq;
            this.base = firstSeq - 1;
            this.reorder = mode == TransferMode.SR ? new ReorderBuffer(firstSeq) : null;
            this.rawSegments = mode == TransferMode.RAW ? new TreeMap<>() : null;
        }
        ReceivedDatagram loop() throws Exception {
            long lastActivity = System.nanoTime();
            while (true) {
                ReceivedDatagram d;
                try {
                    d = channel.receive(POLL_MS);
                } catch (SocketTimeoutException e) {
                    drainOnce();
                    if ((System.nanoTime() - lastActivity) / 1_000_000L > IDLE_TIMEOUT_MS)
                        throw new IOException("CONNECTION_ERROR: sender idle for " + IDLE_TIMEOUT_MS + " ms");
                    continue;
                }
                lastActivity = System.nanoTime();
                Packet p = d.packet();
                if (!d.checksumValid()) {
                    System.out.println("[CKSUM_ERR] " + (p != null ? "Seq #" + (p.getSeqNum() - base) + " " : "")
                            + "corrupted -> packet discarded.");
                    continue;
                }
                if (p == null) continue;
                if (p.hasFlag(Packet.FLAG_FIN)) return d;
                if (p.hasFlag(Packet.FLAG_META)) {
                    channel.send(metaAck, d.senderAddr(), d.senderPort(), false);
                    continue;
                }
                if (p.hasFlag(Packet.FLAG_SYN)) {
                    throw new IOException("previous transfer abandoned by sender");
                }
                if (p.hasFlag(Packet.FLAG_PROBE)) {
                    sendAck(d, mode == TransferMode.SR ? reorder.getRcvBase() - 1 : expected);
                    continue;
                }
                if (!p.hasFlag(Packet.FLAG_DATA)) continue;
                switch (mode) {
                    case RAW -> onRawData(p);
                    case SR -> onSrData(d, p);
                    default -> onInOrderData(d, p);
                }
                drainOnce();
            }
        }
        void onRawData(Packet p) {
            rawSegments.putIfAbsent(p.getSeqNum(), p.getPayload());
        }
        void onInOrderData(ReceivedDatagram d, Packet p) throws Exception {
            int seq = p.getSeqNum();
            if (seq == expected) {
                if (flowBuffer == null) {
                    os.write(p.getPayload());
                } else if (flowBuffer.offer(p.getPayload())) {
                    pendingInFlowBuffer += p.getPayload().length;
                } else {
                    System.out.println("[FLOW] receive buffer full -> Seq #" + (seq - base) + " not accepted, window = "
                            + flowBuffer.getAvailableBytes());
                    sendAck(d, expected);
                    return;
                }
                expected++;
                uniqueSegments++;
                sendAck(d, expected);
            } else if (seq < expected) {
                System.out.println("[DUPLICATE] Seq #" + (seq - base) + " already received -> resent ACK #" + (expected - base) + ".");
                sendAck(d, expected);
            } else {
                System.out.println("[OUT_OF_ORDER] Expected Seq #" + (expected - base) + ", got #" + (seq - base)
                        + " -> discarded, resent ACK #" + (expected - base) + ".");
                sendAck(d, expected);
            }
        }
        void onSrData(ReceivedDatagram d, Packet p) throws Exception {
            int seq = p.getSeqNum();
            if (seq >= reorder.getRcvBase() && !reorder.isInWindow(seq)) return;
            sendAck(d, seq);
            if (reorder.isDuplicate(seq)) {
                System.out.println("[DUPLICATE] Seq #" + (seq - base) + " already received -> resent ACK #" + (seq - base) + ".");
                return;
            }
            int oldBase = reorder.getRcvBase();
            List<byte[]> ready = reorder.insertAndDrainContiguous(seq, p.getPayload());
            if (ready.isEmpty())
                System.out.println("[REORDER_BUF] Seq #" + (seq - base) + " buffered (waiting for Seq #" + (oldBase - base) + ").");
            for (byte[] chunk : ready) {
                deliverBlocking(chunk);
                uniqueSegments++;
            }
        }
        void sendAck(ReceivedDatagram to, int ackNum) throws IOException {
            int window = flowBuffer == null ? DEFAULT_RWND_BYTES : flowBuffer.getAvailableBytes();
            Packet ack = new Packet(0, ackNum, Packet.FLAG_ACK, window, null);
            channel.send(ack, to.senderAddr(), to.senderPort(), false);
        }
        void deliverBlocking(byte[] chunk) throws Exception {
            if (flowBuffer == null) {
                os.write(chunk);
                return;
            }
            while (!flowBuffer.offer(chunk)) {
                drainOnce();
                Thread.sleep(2);
            }
            pendingInFlowBuffer += chunk.length;
        }
        void drainOnce() throws IOException {
            if (flowBuffer == null) return;
            byte[] chunk;
            while ((chunk = flowBuffer.poll()) != null) {
                os.write(chunk);
                pendingInFlowBuffer -= chunk.length;
            }
        }
        void finish() throws Exception {
            if (rawSegments != null) {
                for (byte[] chunk : rawSegments.values()) os.write(chunk);
                uniqueSegments = rawSegments.size();
            }
            long deadline = System.nanoTime() + 30_000_000_000L;
            while (flowBuffer != null && pendingInFlowBuffer > 0) {
                drainOnce();
                if (pendingInFlowBuffer <= 0) break;
                if (System.nanoTime() > deadline) throw new IOException("flow buffer did not drain");
                Thread.sleep(5);
            }
            os.flush();
        }
    }
    private static String sha256Hex(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
