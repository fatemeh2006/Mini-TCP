package transport;
import congestion.CongestionController;
import model.Packet;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;
import java.io.IOException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
public class GbnSender implements TransferStrategy {
    static final int FIXED_WINDOW_PACKETS = 16;
    static final int MAX_BACKOFF_SHIFT = 3;
    static final int MAX_CONSECUTIVE_TIMEOUTS = 8;
    static final int PROBE_INTERVAL_MS = 200;
    static final long THROUGHPUT_SAMPLE_NS = 100_000_000L;
    static final String FAST_RTX_TAG = "RTX_FAST";
    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
                        InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
                        CongestionController cc, FlowController flowController,
                        TransferStats stats, MetricsListener listener) throws Exception {

        final int mss = Packet.DEFAULT_MSS;
        final byte[] data = Files.readAllBytes(filePath);
        final int total = (data.length + mss - 1) / mss;
        final int first = firstDataSeqNum;
        final MetricsListener ml = listener != null ? listener : MetricsListener.noop();
        final FlowController fc = flowController != null ? flowController : FlowController.unlimited();
        final long[] sentAt = new long[total];
        final boolean[] retransmitted = new boolean[total];
        final long t0 = System.nanoTime();
        long bytesSent = 0;
        long lastThroughputSample = t0;
        int base = 0;
        int next = 0;
        long deadline = -1;
        int backoff = 0;
        int dupCount = 0;
        int consecutiveTimeouts = 0;
        if (cc != null) ml.onCwndChanged(0, cc.getCwndBytes(), cc.getSsthreshBytes(), cc.getState(), "START");
        while (base < total) {
            long rwndPackets = ((long) fc.getRwndBytes() + mss - 1) / mss;
            int window = (int) Math.max(0, Math.min(cc != null ? cc.getCwndPackets() : FIXED_WINDOW_PACKETS, rwndPackets));
            if (window == 0 && base == next) {
                fc.waitForWindowOpen(channel, receiverHost, receiverPort, first + next, PROBE_INTERVAL_MS);
                continue;
            }
            while (next < total && next - base < window) {
                int off = next * mss;
                int len = Math.min(mss, data.length - off);
                Packet p = new Packet(first + next, 0, Packet.FLAG_DATA, 0, Arrays.copyOfRange(data, off, off + len));
                channel.send(p, receiverHost, receiverPort, true);
                stats.packetsSent++;
                bytesSent += len;
                sentAt[next] = System.nanoTime();
                if (deadline < 0) deadline = System.nanoTime() + rtoNs(rttEstimator, backoff);
                next++;
            }
            UnreliableChannel.ReceivedDatagram d = null;
            long waitNs = deadline - System.nanoTime();
            if (waitNs > 0) {
                try {
                    d = channel.receive((int) Math.min(Integer.MAX_VALUE, waitNs / 1_000_000L + 1));
                } catch (SocketTimeoutException ignored) {
                    d = null;
                }
            }
            if (d != null && d.checksumValid() && d.packet() != null && d.packet().hasFlag(Packet.FLAG_ACK)) {
                Packet ack = d.packet();
                fc.updateRwnd(ack.getWindow());
                int ackIdx = ack.getAckNum() - first;
                if (ackIdx > base && ackIdx <= next) {
                    int last = ackIdx - 1;
                    if (!retransmitted[last] && rttEstimator != null)
                        rttEstimator.recordSample((System.nanoTime() - sentAt[last]) / 1e6);
                    int ackedBytes = Math.min(ackIdx * mss, data.length) - base * mss;
                    base = ackIdx;
                    dupCount = 0;
                    consecutiveTimeouts = 0;
                    backoff = 0;
                    deadline = base < next ? System.nanoTime() + rtoNs(rttEstimator, 0) : -1;
                    if (cc != null) {
                        cc.onNewAck(ackedBytes);
                        ml.onCwndChanged(elapsed(t0), cc.getCwndBytes(), cc.getSsthreshBytes(), cc.getState(), "NEW_ACK");
                    }
                } else if (ackIdx == base && base < next) {
                    dupCount++;
                    if (dupCount == 3) {
                        if (cc != null) cc.onTripleDupAck();
                        retransmit(channel, receiverHost, receiverPort, data, first, base, mss, retransmitted, stats);
                        bytesSent += segLen(data, base, mss);
                        stats.fastRtx++;
                        System.out.println("[" + FAST_RTX_TAG + "] 3 dup ACKs for Seq #" + (first + base)
                                + " -> [RETRANSMIT] Seq #" + (first + base)
                                + (cc != null ? " (ssthresh=" + cc.getSsthreshBytes() + ", cwnd=" + cc.getCwndBytes() + ")" : ""));
                        if (cc != null)
                            ml.onCwndChanged(elapsed(t0), cc.getCwndBytes(), cc.getSsthreshBytes(), cc.getState(), "FAST_RTX");
                    } else if (dupCount > 3 && cc != null && cc.getState() == CongestionController.State.FAST_RECOVERY) {
                        cc.onAdditionalDupAck();
                        ml.onCwndChanged(elapsed(t0), cc.getCwndBytes(), cc.getSsthreshBytes(), cc.getState(), "FR_INFLATE");
                    }
                }
            }
            if (base < next && deadline >= 0 && System.nanoTime() >= deadline) {
                stats.timeouts++;
                consecutiveTimeouts++;
                if (consecutiveTimeouts > MAX_CONSECUTIVE_TIMEOUTS)
                    throw new IOException("CONNECTION_ERROR: no ACK after " + MAX_CONSECUTIVE_TIMEOUTS + " consecutive timeouts");
                double rtoMs = rttEstimator != null ? rttEstimator.getRtoMs() * (1 << backoff) : 0;
                if (cc != null) cc.onTimeout();
                dupCount = 0;
                for (int i = base; i < next; i++) {
                    retransmit(channel, receiverHost, receiverPort, data, first, i, mss, retransmitted, stats);
                    bytesSent += segLen(data, i, mss);
                }
                System.out.printf("[TIMEOUT] Seq #%d (RTO = %.1f ms) -> [RETRANSMIT] Window Seq #%d..#%d%s%n",
                        first + base, rtoMs, first + base, first + next - 1, cc != null ? " (cwnd reset to 1 MSS)" : "");
                backoff = Math.min(backoff + 1, MAX_BACKOFF_SHIFT);
                deadline = System.nanoTime() + rtoNs(rttEstimator, backoff);
                if (cc != null)
                    ml.onCwndChanged(elapsed(t0), cc.getCwndBytes(), cc.getSsthreshBytes(), cc.getState(), "TIMEOUT");
            }
            long now = System.nanoTime();
            if (now - lastThroughputSample >= THROUGHPUT_SAMPLE_NS) {
                lastThroughputSample = now;
                double el = elapsed(t0);
                if (el > 0) ml.onThroughputSample(el, bytesSent / 1024.0 / el);
            }
        }
        if (rttEstimator != null) {
            stats.finalEstRttMs = rttEstimator.hasSample() ? rttEstimator.getEstRttMs() : null;
            stats.finalRtoMs = rttEstimator.getRtoMs();
        }
        return first + total;
    }
    private static void retransmit(UnreliableChannel ch, InetAddress host, int port, byte[] data, int first,
                                   int idx, int mss, boolean[] retransmitted, TransferStats stats) throws IOException {
        int off = idx * mss;
        int len = Math.min(mss, data.length - off);
        ch.send(new Packet(first + idx, 0, Packet.FLAG_DATA, 0, Arrays.copyOfRange(data, off, off + len)),
                host, port, true);
        retransmitted[idx] = true;
        stats.packetsSent++;
        stats.retransmissions++;
    }
    private static int segLen(byte[] data, int idx, int mss) {
        return Math.min(mss, data.length - idx * mss);
    }
    private static long rtoNs(RttEstimator rtt, int backoffShift) {
        double rtoMs = rtt != null ? rtt.getRtoMs() : RttEstimator.INITIAL_RTO_MS;
        return ((long) (rtoMs * 1_000_000.0)) << backoffShift;
    }
    private static double elapsed(long t0) { return (System.nanoTime() - t0) / 1e9; }
}
