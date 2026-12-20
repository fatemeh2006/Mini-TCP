package transport;

import java.util.List;

/** مالک: [نفر ۲] | فاز ۲ (B2 - بافر بازچینی در ReceiverEngine برای حالت sr) */
public class ReorderBuffer {
    private int rcvBase;

    public ReorderBuffer(int initialExpectedSeq) {
        this.rcvBase = initialExpectedSeq;
    }

    public int getRcvBase() { return rcvBase; }
    
    /**
     * Check if sequence number is within the receive window
     */
    public boolean isInWindow(int seqNum) {
        // TODO: Implement window check based on window size
        // For now, accepting any seqNum >= rcvBase
        return seqNum >= rcvBase;
    }
    
    /**
     * Check if sequence number has already been received (duplicate)
     */
    public boolean isDuplicate(int seqNum) {
        // TODO: Implement duplicate detection
        // For now, returning false (no duplicates tracked yet)
        return false;
    }

    /**
     * TODO [نفر ۲ - فاز ۲ B2]:
     * - ذخیره بسته خارج از ترتیب در بافر (اگر داخل پنجره دریافت باشد و تکراری نباشد)
     * - هر زمان بسته با شماره rcvBase رسید، تمام بسته‌های پیوسته آماده را به ترتیب خارج کرده و برگرداند تا در فایل نوشته شوند.
     */
    public List<byte[]> insertAndDrainContiguous(int seqNum, byte[] payload) {
        throw new UnsupportedOperationException("TODO [نفر ۲ - فاز ۲]");
    }
}
