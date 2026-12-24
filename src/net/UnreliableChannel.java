package net;

import model.ChannelConfig;
import model.Packet;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.*;

public class UnreliableChannel {

    public record ReceivedDatagram(Packet packet, InetAddress senderAddr, int senderPort, boolean checksumValid) {
    }
    private static final long REORDER_HOLD_MS = 15;
    private final DatagramSocket socket;
    private volatile ChannelConfig config;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final List<ScheduledFuture<?>> pendingTasks = new CopyOnWriteArrayList<>();
    private final Random random;
    private Runnable held;
    private int heldSeq;
    private volatile int seqBase = 0;
    private volatile int dataAttempts = 0;
    private volatile long dataBytes = 0;
    private volatile long firstDataNanos = 0;
    public UnreliableChannel(DatagramSocket socket, ChannelConfig config) {
        this(socket, config, new Random());
    }
    public UnreliableChannel(DatagramSocket socket, ChannelConfig config, Random random) {
        this.socket = socket;
        this.config = config;
        this.random = random;
        try {
            socket.setReceiveBufferSize(4 << 20);
            socket.setSendBufferSize(4 << 20);
        } catch (IOException ignored) {
        }
    }

    public synchronized void updateConfig(ChannelConfig config) {
        this.config = config;
    }

    public ChannelConfig getConfig() {
        return config;
    }

    public void setSeqBase(int seqBase) { this.seqBase = seqBase; }
    public int getDataAttempts() { return dataAttempts; }
    public long getDataBytes() { return dataBytes; }
    public long getFirstDataNanos() { return firstDataNanos; }

    public synchronized void send(Packet packet, InetAddress targetAddr, int targetPort, boolean applyDataFaults)
            throws IOException {

        byte[] rawBytes = packet.toBytes();
        long delayMs = Math.max(0L, config.delayMs());
        int seq = packet.getSeqNum() - seqBase;
        boolean reorder = false;
        int fate = 0;

        if (applyDataFaults) {
            if (firstDataNanos == 0) firstDataNanos = System.nanoTime();
            dataAttempts++;
            dataBytes += packet.getPayload().length;

            if (config.lossRate() > 0 && random.nextDouble() < config.lossRate()) {
                System.out.println("[LOSS] Seq #" + seq + " dropped by channel");
                tap(packet, applyDataFaults, 1);
                return;
            }
            if (config.corruptRate() > 0 && random.nextDouble() < config.corruptRate()) {
                corruptRandomBit(rawBytes);
                fate = 2;
                System.out.println("[CORRUPT] Seq #" + seq + " bit flipped by channel");
            }
            reorder = config.reorderRate() > 0 && random.nextDouble() < config.reorderRate();
        }

        tap(packet, applyDataFaults, reorder && held == null ? 3 : fate);

        final byte[] bytesToSend = rawBytes;
        final long delay = delayMs;
        Runnable transmit = () -> dispatch(bytesToSend, targetAddr, targetPort, delay);

        if (reorder && held == null) {
            held = transmit;
            heldSeq = seq;
            final Runnable mine = transmit;
            scheduler.schedule(() -> releaseHeld(mine), REORDER_HOLD_MS, TimeUnit.MILLISECONDS);
            return;
        }

        transmit.run();
        if (applyDataFaults && held != null) {
            System.out.println("[REORDER] Seq #" + heldSeq + " delayed behind Seq #" + seq);
            Runnable h = held;
            held = null;
            h.run();
        }
    }

    private void tap(Packet p, boolean data, int fate) {
        Tap.emit(new Tap.Ev(data, p.getFlags(), p.getSeqNum(), p.getAckNum(), socket.getLocalPort(), fate, 0, 0, null));
    }

    private synchronized void releaseHeld(Runnable expected) {
        if (held != null && (expected == null || held == expected)) {
            Runnable h = held;
            held = null;
            h.run();
        }
    }

    private void dispatch(byte[] bytes, InetAddress addr, int port, long delayMs) {
        Runnable task = () -> {
            try {
                if (!socket.isClosed()) {
                    socket.send(new DatagramPacket(bytes, bytes.length, addr, port));
                }
            } catch (IOException ignored) {
            }
        };
        if (delayMs > 0) {
            pendingTasks.removeIf(ScheduledFuture::isDone);
            pendingTasks.add(scheduler.schedule(task, delayMs, TimeUnit.MILLISECONDS));
        } else {
            task.run();
        }
    }

    private void corruptRandomBit(byte[] data) {
        if (data.length == 0)
            return;
        int byteIndex = random.nextInt(data.length);
        int bitIndex = random.nextInt(8);
        data[byteIndex] = (byte) (data[byteIndex] ^ (1 << bitIndex));
    }

    public ReceivedDatagram receive(int timeoutMs) throws IOException, SocketTimeoutException {
        socket.setSoTimeout(timeoutMs);
        byte[] buffer = new byte[Packet.HEADER_SIZE + Packet.DEFAULT_MSS + 128];
        DatagramPacket udpPacket = new DatagramPacket(buffer, buffer.length);
        socket.receive(udpPacket);
        int length = udpPacket.getLength();
        if (length < Packet.HEADER_SIZE) {
            return new ReceivedDatagram(new Packet(0, 0, (byte) 0, 0, null),
                    udpPacket.getAddress(), udpPacket.getPort(), false);
        }
        boolean valid = ChecksumUtil.verify(buffer, length);
        Packet packet = Packet.fromBytes(buffer, length);
        return new ReceivedDatagram(packet, udpPacket.getAddress(), udpPacket.getPort(), valid);
    }

    public void flushPending() {
        releaseHeld(null);
        List<ScheduledFuture<?>> snapshot = new ArrayList<>(pendingTasks);
        long deadline = System.currentTimeMillis() + Math.max(300L, config.delayMs() * 2L + 300L);
        for (ScheduledFuture<?> f : snapshot) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0)
                break;
            try {
                f.get(remaining, TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
            }
        }
        pendingTasks.removeIf(ScheduledFuture::isDone);
    }

    public void shutdown() {
        try {
            scheduler.shutdownNow();
        } catch (Exception ignored) {
        }
    }
}
