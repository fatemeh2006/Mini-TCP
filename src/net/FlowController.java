package net;

import java.net.InetAddress;

/**
 * مالک: [نفر ۱] | فاز ۲ (B1)
 * نکته مهم: این کلاس در فاز ۱ هم در پروژه وجود دارد و با unlimited() همیشه پنجره باز برمی‌گرداند.
 * در فاز ۲ منطق پویا و ارسال Zero Window Probe در همین کلاس تکمیل می‌شود.
 */
public class FlowController {
    private int advertisedRwndBytes;
    private final boolean enabled;

    private FlowController(int initialRwndBytes, boolean enabled) {
        this.advertisedRwndBytes = initialRwndBytes;
        this.enabled = enabled;
    }

    /** مورد استفاده در فاز ۱ (کنترل جریان غیرفعال، پنجره همیشه بزرگ) */
    public static FlowController unlimited() {
        return new FlowController(Integer.MAX_VALUE, false);
    }

    /** مورد استفاده در فاز ۲ (B1 فعال) */
    public static FlowController createDynamic(int initialRwndBytes) {
        return new FlowController(initialRwndBytes, true);
    }

    public synchronized void updateRwnd(int newRwndBytes) {
        if (enabled) this.advertisedRwndBytes = Math.max(0, newRwndBytes);
    }

    public synchronized int getRwndBytes() { return advertisedRwndBytes; }
    public synchronized boolean isZeroWindow() { return enabled && advertisedRwndBytes == 0; }

    /**
     * TODO [نفر ۱ - فاز ۲ B1]: هنگام صفر شدن rwnd، ارسال دوره‌ای بسته با پرچم FLAG_PROBE
     * و انتظار تا دریافت ACK با rwnd > 0 (چاپ لاگ‌های [FLOW]).
     */
    public void waitForWindowOpen(UnreliableChannel channel, InetAddress host, int port,
                                  int probeSeqNum, int probeIntervalMs) throws Exception {
        if (!isZeroWindow()) return;
        throw new UnsupportedOperationException("TODO [نفر ۱ - فاز ۲]");
    }
}