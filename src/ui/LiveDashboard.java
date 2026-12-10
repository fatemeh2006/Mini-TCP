package ui;

import congestion.CongestionController;

/** مالک: [نفر ۳] | فاز ۲ (B4 - داشبورد زنده با دستور dashboard on) */
public class LiveDashboard implements MetricsListener {
    private boolean enabled = false;

    /** TODO [نفر ۳ - فاز ۲ B4]: باز کردن پنجره Java Swing با نمودار زنده cwnd، ssthresh و Throughput */
    public void enable() {
        this.enabled = true;
        throw new UnsupportedOperationException("TODO [نفر ۳ - فاز ۲]");
    }

    public void disable() { this.enabled = false; }
    public boolean isEnabled() { return enabled; }

    /** TODO [نفر ۳ - فاز ۲ B4]: ریست کردن نمودار هنگام شروع انتقال فایل جدید */
    public void resetForNewTransfer(String title) {
        throw new UnsupportedOperationException("TODO [نفر ۳ - فاز ۲]");
    }

    @Override
    public void onCwndChanged(double elapsedSec, int cwndBytes, int ssthreshBytes,
                              CongestionController.State state, String eventTag) {
        if (!enabled) return;
        // TODO [نفر ۳ - فاز ۲ B4]: SwingUtilities.invokeLater(...) برای آپدیت امن گراف
    }

    @Override
    public void onThroughputSample(double elapsedSec, double throughputKiBs) {
        if (!enabled) return;
        // TODO [نفر ۳ - فاز ۲ B4]: آپدیت نمودار لحظه‌ای Throughput
    }
}