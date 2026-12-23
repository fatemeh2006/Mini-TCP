package net;

import java.util.ArrayDeque;
import java.util.Queue;

public class BoundedReceiveBuffer {
    private final int capacityBytes;
    private final int slowReadDelayMs;
    private final Queue<byte[]> buffer = new ArrayDeque<>();
    private int currentSize = 0;

    public BoundedReceiveBuffer(int capacityBytes, int slowReadDelayMs) {
        this.capacityBytes = capacityBytes;
        this.slowReadDelayMs = slowReadDelayMs;
    }

    public synchronized boolean offer(byte[] data) {
        if (data == null || data.length == 0) {
            return true;
        }
        if (currentSize + data.length > capacityBytes) {
            return false;
        }
        buffer.offer(data);
        currentSize += data.length;
        notifyAll();
        return true;
    }

    public byte[] poll() {
        if (slowReadDelayMs > 0) {
            try {
                Thread.sleep(slowReadDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }

        synchronized (this) {
            if (buffer.isEmpty()) {
                return null;
            }
            byte[] data = buffer.poll();
            if (data != null) {
                currentSize -= data.length;
                notifyAll();
            }
            return data;
        }
    }

    public synchronized int getAvailableBytes() {
        return Math.max(0, capacityBytes - currentSize);
    }

    public synchronized int getCapacityBytes() {
        return capacityBytes;
    }

    public synchronized int getCurrentSize() {
        return currentSize;
    }
}