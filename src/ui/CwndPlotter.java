package ui;

import java.nio.file.Path;
import java.util.List;

/** مالک: [نفر ۳] | فاز ۱ (M6: saveCwndChart) و فاز ۲ (B3: saveComparisonChart) */
public class CwndPlotter {
    public record DataPoint(double timeSec, double cwndMss, double ssthreshMss, String eventTag) {}

    /** TODO [نفر ۳ - فاز ۱ M6]: رسم نمودار دندان‌اره‌ای cwnd و ssthresh در cwnd_plot.png */
    public static void saveCwndChart(List<DataPoint> history, Path outputPng) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /** TODO [نفر ۳ - فاز ۲ B3]: رسم نمودار مقایسه‌ای در tahoe_vs_reno.png */
    public static void saveComparisonChart(List<DataPoint> renoHistory,
                                           List<DataPoint> tahoeHistory,
                                           Path outputPng) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }
}