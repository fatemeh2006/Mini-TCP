package ui;

import congestion.CongestionController;

/** الگوی Observer برای ثبت نقاط نمودار (M6/B3) و آپدیت زنده داشبورد (B4) */
public interface MetricsListener {
    void onCwndChanged(double elapsedSec, int cwndBytes, int ssthreshBytes,
                       CongestionController.State state, String eventTag);

    void onThroughputSample(double elapsedSec, double throughputKiBs);

    static MetricsListener noop() {
        return new MetricsListener() {
            @Override public void onCwndChanged(double t, int c, int s, CongestionController.State st, String e) {}
            @Override public void onThroughputSample(double t, double th) {}
        };
    }
}