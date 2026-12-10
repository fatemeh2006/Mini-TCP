package transport;

/** مالک: [نفر ۱] | فاز ۱ (M4) */
public class RttEstimator {
    public static final double ALPHA = 0.125;
    public static final double BETA  = 0.25;
    public static final double INITIAL_RTO_MS = 500.0;
    public static final double MIN_RTO_MS = 20.0;

    private boolean hasSample = false;
    private double estRttMs = 0.0;
    private double devRttMs = 0.0;

    /**
     * TODO [نفر ۱]: پیاده‌سازی فرمول پویا:
     * نمونه اول: EstRTT = sample, DevRTT = sample / 2
     * نمونه‌های بعدی: DevRTT از EstRTT_old محاسبه شود.
     * (نکته: این متد برای بسته‌های Retransmit شده صدا زده نمی‌شود)
     */
    public void recordSample(double sampleRttMs) {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }

    public double getRtoMs() {
        if (!hasSample) return INITIAL_RTO_MS;
        return Math.max(MIN_RTO_MS, estRttMs + 4.0 * devRttMs);
    }

    public double getEstRttMs() { return estRttMs; }
    public double getDevRttMs() { return devRttMs; }
    public boolean hasSample() { return hasSample; }
}