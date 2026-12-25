package net;

import model.Packet;
import java.io.IOException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;

public class FlowController {

    private static final int MAX_UNANSWERED_PROBES = 10;

    private int advertisedRwndBytes;
    private final boolean enabled;

    private FlowController(int initialRwnd, boolean enabled) {
        this.advertisedRwndBytes = initialRwnd;
        this.enabled = enabled;
    }

    public static FlowController unlimited() {
        return new FlowController(Integer.MAX_VALUE, false);
    }

    public static FlowController createDynamic(int initialRwnd) {
        return new FlowController(initialRwnd, true);
    }

    public synchronized void updateRwnd(int newRwnd) {
        if (!enabled)
            return;
        this.advertisedRwndBytes = Math.max(0, newRwnd);
    }

    public synchronized int getRwndBytes() {
        return advertisedRwndBytes;
    }

    public synchronized boolean isZeroWindow() {
        return enabled && advertisedRwndBytes == 0;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void waitForWindowOpen(UnreliableChannel channel, String targetHost, int targetPort,
                                  int probeSeqNum, int probeIntervalMs) throws IOException, InterruptedException {
        if (!isZeroWindow()) {
            return;
        }

        System.out.println("[FLOW] Receiver advertised rwnd = 0 -> pausing data transmission");
        InetAddress targetAddress = InetAddress.getByName(targetHost);

        Packet probePacket = new Packet(
                probeSeqNum,
                0,
                Packet.FLAG_PROBE,
                0,
                new byte[0]);

        int unanswered = 0;
        while (isZeroWindow()) {
            if (++unanswered > MAX_UNANSWERED_PROBES)
                throw new IOException("CONNECTION_ERROR: no reply to Zero Window Probe");
            System.out.println("[FLOW] Sending Zero Window Probe...");
            channel.send(probePacket, targetAddress, targetPort, false);

            long waitStart = System.currentTimeMillis();
            while (System.currentTimeMillis() - waitStart < probeIntervalMs) {
                int remainingTimeout = (int) (probeIntervalMs - (System.currentTimeMillis() - waitStart));
                if (remainingTimeout <= 0)
                    break;

                try {
                    UnreliableChannel.ReceivedDatagram rd = channel.receive(remainingTimeout);
                    if (rd != null && rd.packet() != null && rd.checksumValid()) {
                        Packet ackPkt = rd.packet();
                        if (!ackPkt.hasFlag(Packet.FLAG_ACK)) continue;
                        unanswered = 0;
                        updateRwnd(ackPkt.getWindow());
                        if (!isZeroWindow()) {
                            System.out.println("[FLOW] Receiver advertised rwnd = " + getRwndBytes()
                                    + " -> resuming transmission");
                            return;
                        }
                    }
                } catch (SocketTimeoutException e) {
                    break;
                }
            }
        }
    }
}