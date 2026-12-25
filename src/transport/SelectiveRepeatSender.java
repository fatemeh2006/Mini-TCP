package transport;

import congestion.CongestionController;
import model.Packet;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import net.UnreliableChannel.ReceivedDatagram;
import ui.MetricsListener;

import java.io.IOException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class SelectiveRepeatSender implements TransferStrategy {
    static final int FIXED_WINDOW_PACKETS = 16;
    static final int MAX_WINDOW_PACKETS = ReorderBuffer.DEFAULT_WINDOW_PACKETS / 2;
    static final int MAX_BACKOFF_SHIFT = 3;
    static final int MAX_ATTEMPTS = 10;
    static final int PROBE_INTERVAL_MS = 200;
    static final double DEFAULT_RTO_MS = 500.0;
    static final long THROUGHPUT_SAMPLE_NS = 100_000_000L;
    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
                        InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
                        CongestionController cc, FlowController flowController,
                        TransferStats stats, MetricsListener listener) throws Exception {

        final int mss = Packet.DEFAULT_MSS;
        final byte[] data = Files.readAllBytes(filePath);
        final int total = (data.length + mss - 1) / mss;
        final int first = firstDataSeqNum;
        final MetricsListener ml = listener;
        final FlowController fc = flowController != null ? flowController : FlowController.unlimited();

        final boolean[] acked = new boolean[total];
        final boolean[] retransmitted = new boolean[total];
        final long[] sentAt = new long[total];
        final long[] deadline = new long[total];
        final int[] attempts = new int[total];

        final long t0 = System.nanoTime();
        long bytesSent = 0;
        long lastThroughputSample = t0;
        int base = 0;
        int next = 0;

        if (cc != null) notifyCwnd(ml, 0, cc, "START");

        while (base < total) {
            // W = min(cwnd, rwnd), counted in whole segments that fit inside rwnd
            long rwndPackets = fc.getRwndBytes() / mss;
            if (total > 0 && data.length - base * (long) mss <= fc.getRwndBytes()) rwndPackets = total - base;
            int window = (int) Math.max(0, Math.min(Math.min(cc != null ? cc.getWindowSize() : FIXED_WINDOW_PACKETS,
                    MAX_WINDOW_PACKETS), rwndPackets));

            if (window == 0 && base == next) {
                fc.waitForWindowOpen(channel, receiverHost.getHostAddress(), receiverPort, first + next, PROBE_INTERVAL_MS);
                continue;
            }
            while (next < total && next - base < window) {
                bytesSent += transmit(channel, receiverHost, receiverPort, data, first, next, mss);
                stats.packetsSent++;
                sentAt[next] = System.nanoTime();
                attempts[next] = 1;
                deadline[next] = sentAt[next] + rtoNs(rttEstimator, 0);
                next++;
            }
            long nearest = Long.MAX_VALUE;
            for (int i = base; i < next; i++) if (!acked[i]) nearest = Math.min(nearest, deadline[i]);
            ReceivedDatagram d = null;
            long waitNs = nearest - System.nanoTime();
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
                int idx = ack.getAckNum() - first;
                if (idx >= base && idx < next && !acked[idx]) {
                    acked[idx] = true;
                    if (!retransmitted[idx] && rttEstimator != null)
                        rttEstimator.recordSample((System.nanoTime() - sentAt[idx]) / 1e6);
                    while (base < next && acked[base]) base++;
                    if (cc != null) {
                        cc.onNewAck();
                        notifyCwnd(ml, elapsed(t0), cc, "NEW_ACK");
                    }
                }
            }
            long now = System.nanoTime();
            boolean anyExpired = false;
            for (int i = base; i < next; i++) {
                if (acked[i] || deadline[i] > now) continue;
                if (attempts[i] >= MAX_ATTEMPTS)
                    throw new IOException("CONNECTION_ERROR: Seq #" + (first + i) + " not acknowledged after "
                            + MAX_ATTEMPTS + " attempts");
                stats.timeouts++;
                System.out.println("[TIMEOUT] Seq #" + (i + 1) + " -> [RETRANSMIT] Only Seq #" + (i + 1));
                bytesSent += transmit(channel, receiverHost, receiverPort, data, first, i, mss);
                stats.packetsSent++;
                stats.retransmissions++;
                retransmitted[i] = true;
                attempts[i]++;
                deadline[i] = now + rtoNs(rttEstimator, Math.min(attempts[i] - 1, MAX_BACKOFF_SHIFT));
                anyExpired = true;
            }
            if (anyExpired && cc != null) {
                cc.onTimeout();
                notifyCwnd(ml, elapsed(t0), cc, "TIMEOUT");
            }
            if (now - lastThroughputSample >= THROUGHPUT_SAMPLE_NS) {
                lastThroughputSample = now;
                double el = elapsed(t0);
                if (ml != null && el > 0) ml.onThroughputSample(el, bytesSent / 1024.0 / el);
            }
        }
        if (rttEstimator != null) {
            stats.finalEstRttMs = rttEstimator.hasSample() ? Double.valueOf((double) rttEstimator.getEstRttMs()) : null;
            stats.finalRtoMs = (double) rttEstimator.getRtoMs();
        }
        return first + total;
    }

    private static int transmit(UnreliableChannel ch, InetAddress host, int port, byte[] data, int first,
                                int idx, int mss) throws IOException {
        int off = idx * mss;
        int len = Math.min(mss, data.length - off);
        ch.send(new Packet(first + idx, 0, Packet.FLAG_DATA, 0, Arrays.copyOfRange(data, off, off + len)),
                host, port, true);
        return len;
    }

    private static long rtoNs(RttEstimator rtt, int backoffShift) {
        double rtoMs = rtt != null ? rtt.getRtoMs() : DEFAULT_RTO_MS;
        return ((long) (rtoMs * 1_000_000.0)) << backoffShift;
    }

    private static void notifyCwnd(MetricsListener ml, double t, CongestionController cc, String tag) {
        if (ml == null) return;
        ml.onCwndChanged(t, (int) Math.round(cc.getCwnd() * Packet.DEFAULT_MSS),
                (int) Math.round(cc.getSsthresh() * Packet.DEFAULT_MSS), cc.getState(), tag);
    }

    private static double elapsed(long t0) { return (System.nanoTime() - t0) / 1e9; }
}