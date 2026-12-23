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

    private final DatagramSocket socket;
    private volatile ChannelConfig config;
    private final ScheduledExecutorService scheduler;
    private final List<ScheduledFuture<?>> pendingTasks = new CopyOnWriteArrayList<>();
    private final Random random;

    public UnreliableChannel(DatagramSocket socket, ChannelConfig config) {
        this.socket = socket;
        this.config = config;
        this.scheduler = Executors.newScheduledThreadPool(4);
        this.random = new Random();
    }

    public synchronized void updateConfig(ChannelConfig config) {
        this.config = config;
    }

    public ChannelConfig getConfig() {
        return config;
    }

    public void send(Packet packet, InetAddress targetAddr, int targetPort, boolean applyDataFaults)
            throws IOException {

        byte[] rawBytes = packet.toBytes();
        long delayMs = Math.max(0L, config.delayMs());

        if (applyDataFaults) {
            if (config.lossRate() > 0 && random.nextDouble() < config.lossRate()) {
                System.out.println("[LOSS] Seq #" + packet.getSeqNum() + " dropped by channel");
                return;
            }

            if (config.corruptRate() > 0 && random.nextDouble() < config.corruptRate()) {
                rawBytes = rawBytes.clone();
                corruptRandomBit(rawBytes);
                System.out.println("[CORRUPT] Seq #" + packet.getSeqNum() + " bit flipped by channel");
            }

            if (config.reorderRate() > 0 && random.nextDouble() < config.reorderRate()) {
                long extra = 40L + random.nextInt(80);
                delayMs = (delayMs > 0 ? delayMs : 10L) + extra;
            }
        }

        final byte[] bytesToSend = rawBytes;
        Runnable transmitTask = () -> {
            try {
                if (!socket.isClosed()) {
                    DatagramPacket udpPacket = new DatagramPacket(bytesToSend, bytesToSend.length, targetAddr,
                            targetPort);
                    socket.send(udpPacket);
                }
            } catch (IOException ignored) {
            }
        };

        if (delayMs > 0) {
            ScheduledFuture<?> future = scheduler.schedule(transmitTask, delayMs, TimeUnit.MILLISECONDS);
            pendingTasks.add(future);
            scheduler.schedule(() -> pendingTasks.remove(future), delayMs + 20, TimeUnit.MILLISECONDS);
        } else {
            transmitTask.run();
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
        boolean valid = ChecksumUtil.verify(buffer, length);
        Packet packet = Packet.fromBytes(buffer, length);
        return new ReceivedDatagram(packet, udpPacket.getAddress(), udpPacket.getPort(), valid);
    }

    public void flushPending() {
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