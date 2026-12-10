package net;

/** مالک: [نفر ۱] | فاز ۲ (B1 - سمت Receiver) */
public class BoundedReceiveBuffer {
    private final int capacityBytes;
    private final int slowReadDelayMs;

    public BoundedReceiveBuffer(int capacityBytes, int slowReadDelayMs) {
        this.capacityBytes = capacityBytes;
        this.slowReadDelayMs = slowReadDelayMs;
    }

    /** TODO [نفر ۱ - فاز ۲ B1]: نوشتن داده بسته در بافر محدود (اگر بسته FLAG_PROBE باشد در فایل نوشته نشود) */
    public synchronized boolean offer(byte[] data) {
        throw new UnsupportedOperationException("TODO [نفر ۱ - فاز ۲]");
    }

    /** TODO [نفر ۱ - فاز ۲ B1]: تخلیه تدریجی از بافر به فایل مقصد در یک ترد پس‌زمینه */
    public synchronized byte[] poll() {
        throw new UnsupportedOperationException("TODO [نفر ۱ - فاز ۲]");
    }

    /** TODO [نفر ۱ - فاز ۲ B1]: فضای خالی فعلی بافر به بایت برای درج در فیلد window بسته‌های ACK */
    public synchronized int getAvailableBytes() {
        throw new UnsupportedOperationException("TODO [نفر ۱ - فاز ۲]");
    }
}