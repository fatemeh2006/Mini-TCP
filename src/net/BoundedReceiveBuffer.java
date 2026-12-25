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

    /** Waits for the next chunk (slow application reader). The chunk keeps its space until release(). */
    public byte[] take() throws InterruptedException {
        synchronized (this) {
            while (buffer.isEmpty()) wait();
        }
        if (slowReadDelayMs > 0) Thread.sleep(slowReadDelayMs);
        synchronized (this) {
            return buffer.peek();
        }
    }

    /** Frees the space of the chunk returned by take(), after it has been consumed. */
    public synchronized void release() {
        byte[] data = buffer.poll();
        if (data != null) {
            currentSize -= data.length;
            notifyAll();
        }
    }

    /** Window to advertise: 0 when not even one full segment fits (avoids silly window). */
    public synchronized int getAdvertisedWindow(int mss) {
        int free = capacityBytes - currentSize;
        return free < mss ? 0 : free;
    }

    public synchronized boolean awaitEmpty(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (currentSize > 0) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) return false;
            wait(left);
        }
        return true;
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