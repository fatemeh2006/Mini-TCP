package transport;

import congestion.CongestionController;
import model.Packet;
import model.TransferMode;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class StopAndWaitSender implements TransferStrategy {

    @Override
    public int sendFile(
            Path filePath,
            int firstDataSeqNum,
            UnreliableChannel channel,
            InetAddress receiverHost,
            int receiverPort,
            RttEstimator rttEstimator,
            CongestionController cc,
            FlowController flowController,
            TransferStats stats,
            MetricsListener listener) throws Exception {

        long fileSizeBytes = Files.size(filePath);
        String fileName = filePath.getFileName().toString();

        long startTimeNs = System.nanoTime();
        int currentSeq = firstDataSeqNum;
        int packetsSent = 0;
        int retransmissions = 0;
        int timeouts = 0;
        double lastStableRtoMs = (rttEstimator != null) ? rttEstimator.getRtoMs() : 500.0;

        try (InputStream in = Files.newInputStream(filePath)) {
            byte[] buffer = new byte[Packet.DEFAULT_MSS];
            int bytesRead;

            while ((bytesRead = in.read(buffer)) != -1) {
                byte[] chunk = (bytesRead == buffer.length) ? buffer : Arrays.copyOf(buffer, bytesRead);

                if (flowController != null && flowController.isZeroWindow()) {
                    flowController.waitForWindowOpen(
                            channel,
                            receiverHost.getHostAddress(),
                            receiverPort,
                            currentSeq,
                            Math.max(200, (rttEstimator != null) ? (int) rttEstimator.getRtoMs() : 500));
                }

                int advertisedWindow = (flowController != null) ? flowController.getRwndBytes() : 64;

                Packet dataPkt = new Packet(
                        currentSeq,
                        0,
                        Packet.FLAG_DATA,
                        advertisedWindow,
                        chunk);

                int rel = currentSeq - firstDataSeqNum + 1;
                boolean acked = false;
                boolean isRetransmit = false;
                int consecutive = 0;

                while (!acked) {
                    long rto = (rttEstimator != null) ? rttEstimator.getRtoMs() : 500L;
                    long sendTimeNs = System.nanoTime();
                    channel.send(dataPkt, receiverHost, receiverPort, true);
                    packetsSent++;
                    if (isRetransmit) retransmissions++;
                    if (listener != null) listener.onPacketSent(currentSeq, chunk.length);
                    long deadline = sendTimeNs + rto * 1_000_000L;
                    while (!acked) {
                        long leftNs = deadline - System.nanoTime();
                        if (leftNs <= 0) break;
                        UnreliableChannel.ReceivedDatagram rcvd;
                        try {
                            rcvd = channel.receive((int) (leftNs / 1_000_000L) + 1);
                        } catch (SocketTimeoutException e) {
                            break;
                        }
                        if (!rcvd.checksumValid()) continue;
                        Packet ackPkt = rcvd.packet();
                        if (!ackPkt.hasFlag(Packet.FLAG_ACK) || ackPkt.getAckNum() != currentSeq + 1) continue;
                        acked = true;
                        if (flowController != null) flowController.updateRwnd(ackPkt.getWindow());
                        if (rttEstimator != null && !isRetransmit) {
                            double sampleRttMs = (System.nanoTime() - sendTimeNs) / 1_000_000.0;
                            rttEstimator.recordSample(sampleRttMs);
                            lastStableRtoMs = rttEstimator.getRtoMs();
                            if (listener != null) {
                                listener.onRttSample(sampleRttMs, rttEstimator.getEstRttMs(), lastStableRtoMs);
                            }
                        } else if (rttEstimator != null) {
                            rttEstimator.resetBackoff();
                        }
                        if (listener != null) listener.onPacketAcked(ackPkt.getAckNum());
                        if (isRetransmit) System.out.println("[ACK] Seq #" + rel + " confirmed");
                    }

                    if (!acked) {
                        timeouts++;
                        if (stats != null) stats.timeouts = timeouts;
                        if (++consecutive > 8) {
                            throw new java.io.IOException("CONNECTION_ERROR");
                        }
                        isRetransmit = true;
                        if (rttEstimator != null) rttEstimator.onTimeout();
                        if (stats != null) stats.retransmissions = retransmissions;
                        System.out.println("[TIMEOUT] Seq #" + rel + " (RTO = " + rto + " ms) -> [RETRANSMIT] Seq #" + rel);
                        if (listener != null) listener.onPacketLoss(currentSeq, "Timeout (Stop-and-Wait)");
                    }
                }
                currentSeq++;
            }
        }

        channel.flushPending();
        long totalTimeNs = System.nanoTime() - startTimeNs;
        double completionSec = totalTimeNs / 1_000_000_000.0;

        if (stats != null) {
            stats.mode = TransferMode.STOP_AND_WAIT;
            stats.status = TransferStats.Status.OK;
            stats.fileName = fileName;
            stats.fileSizeBytes = fileSizeBytes;
            stats.packetsSent = packetsSent;
            stats.retransmissions = retransmissions;
            stats.timeouts = timeouts;
            stats.completionTimeSec = completionSec;
            stats.throughputKiBs = completionSec > 0
                    ? ((packetsSent * (double) Packet.DEFAULT_MSS) / 1024.0) / completionSec
                    : 0.0;
            stats.goodputKiBs = completionSec > 0 ? (fileSizeBytes / 1024.0) / completionSec : 0.0;
            if (rttEstimator != null) {
                stats.finalEstRttMs = rttEstimator.getEstRttMs();
                stats.finalRtoMs = lastStableRtoMs;
            }
        }

        return currentSeq;
    }
}
