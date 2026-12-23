package ui;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;

public class CwndPlotter {
    public record DataPoint(double timeSec, double cwndMss, double ssthreshMss, String eventTag) {}

    public static void saveCwndChart(List<DataPoint> history, Path outputPng) throws Exception {
        int width = 900;
        int height = 500;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(248, 249, 250));
        g.fillRect(0, 0, width, height);

        int padLeft = 70;
        int padRight = 40;
        int padTop = 60;
        int padBottom = 60;
        int plotW = width - padLeft - padRight;
        int plotH = height - padTop - padBottom;

        g.setColor(Color.WHITE);
        g.fillRect(padLeft, padTop, plotW, plotH);
        g.setColor(new Color(220, 224, 230));
        g.drawRect(padLeft, padTop, plotW, plotH);

        if (history == null || history.isEmpty()) {
            g.setColor(Color.GRAY);
            g.drawString("No data available to plot", width / 2 - 60, height / 2);
            g.dispose();
            ImageIO.write(image, "PNG", outputPng.toFile());
            return;
        }

        double maxTime = history.stream().mapToDouble(DataPoint::timeSec).max().orElse(1.0);
        if (maxTime <= 0) maxTime = 1.0;
        double maxCwnd = history.stream().mapToDouble(d -> Math.max(d.cwndMss(), d.ssthreshMss())).max().orElse(20.0);
        maxCwnd = Math.max(maxCwnd * 1.15, 10.0);

        g.setColor(new Color(235, 238, 242));
        for (int i = 1; i <= 5; i++) {
            int y = padTop + (int) (plotH * (1.0 - (double) i / 5));
            g.drawLine(padLeft, y, padLeft + plotW, y);
            int x = padLeft + (int) (plotW * ((double) i / 5));
            g.drawLine(x, padTop, x, padTop + plotH);
        }

        g.setColor(new Color(230, 126, 34));
        Stroke dashed = new BasicStroke(2.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10.0f, new float[]{6.0f, 6.0f}, 0.0f);
        Stroke solid = new BasicStroke(2.2f);
        g.setStroke(dashed);

        int prevX = -1, prevYSst = -1, prevYCwnd = -1;
        for (DataPoint dp : history) {
            int x = padLeft + (int) ((dp.timeSec() / maxTime) * plotW);
            int ySst = padTop + plotH - (int) ((dp.ssthreshMss() / maxCwnd) * plotH);

            if (prevX != -1) {
                g.drawLine(prevX, prevYSst, x, ySst);
            }
            prevX = x;
            prevYSst = ySst;
        }

        g.setStroke(solid);
        g.setColor(new Color(41, 128, 185));
        prevX = -1;
        for (DataPoint dp : history) {
            int x = padLeft + (int) ((dp.timeSec() / maxTime) * plotW);
            int yCwnd = padTop + plotH - (int) ((dp.cwndMss() / maxCwnd) * plotH);

            if (prevX != -1) {
                g.drawLine(prevX, prevYCwnd, x, yCwnd);
            }

            if ("TIMEOUT".equals(dp.eventTag()) || "FAST_RTX".equals(dp.eventTag())) {
                g.setColor("TIMEOUT".equals(dp.eventTag()) ? new Color(231, 76, 60) : new Color(142, 68, 173));
                g.fillOval(x - 3, yCwnd - 3, 6, 6);
                g.setColor(new Color(41, 128, 185));
            }

            prevX = x;
            prevYCwnd = yCwnd;
        }

        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.setColor(new Color(44, 62, 80));
        g.drawString("TCP Congestion Window Evolution (cwnd & ssthresh)", padLeft, 35);

        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.setColor(Color.DARK_GRAY);
        g.drawString("Time (seconds)", padLeft + plotW / 2 - 40, height - 20);
        g.drawString("MSS", 25, padTop - 10);

        for (int i = 0; i <= 5; i++) {
            int x = padLeft + (int) (plotW * (i / 5.0));
            g.drawString(String.format("%.2f", maxTime * i / 5), x - 12, padTop + plotH + 18);
        }
        g.setColor(new Color(231, 76, 60));
        g.fillOval(padLeft, 44, 8, 8);
        g.setColor(Color.DARK_GRAY);
        g.drawString("Timeout", padLeft + 14, 52);
        g.setColor(new Color(142, 68, 173));
        g.fillOval(padLeft + 80, 44, 8, 8);
        g.setColor(Color.DARK_GRAY);
        g.drawString("Fast Retransmit (3 dup ACKs)", padLeft + 94, 52);

        for (int i = 0; i <= 5; i++) {
            double val = (maxCwnd / 5) * i;
            int y = padTop + plotH - (int) ((val / maxCwnd) * plotH);
            g.drawString(String.format("%.0f", val), padLeft - 35, y + 5);
        }

        g.setColor(new Color(41, 128, 185));
        g.fillRect(width - 250, 25, 15, 8);
        g.drawString("cwnd (MSS)", width - 230, 33);

        g.setColor(new Color(230, 126, 34));
        g.fillRect(width - 140, 25, 15, 8);
        g.drawString("ssthresh (MSS)", width - 120, 33);

        g.dispose();
        ImageIO.write(image, "PNG", outputPng.toFile());
    }

    public static void saveComparisonChart(List<DataPoint> renoHistory,
                                           List<DataPoint> tahoeHistory,
                                           Path outputPng) throws Exception {
        int width = 950;
        int height = 520;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(new Color(250, 250, 250));
        g.fillRect(0, 0, width, height);

        int padLeft = 70, padRight = 40, padTop = 60, padBottom = 60;
        int plotW = width - padLeft - padRight;
        int plotH = height - padTop - padBottom;

        g.setColor(Color.WHITE);
        g.fillRect(padLeft, padTop, plotW, plotH);
        g.setColor(new Color(220, 224, 230));
        g.drawRect(padLeft, padTop, plotW, plotH);

        double maxTime = 1.0;
        if (renoHistory != null) {
            maxTime = Math.max(maxTime, renoHistory.stream().mapToDouble(DataPoint::timeSec).max().orElse(1.0));
        }
        if (tahoeHistory != null) {
            maxTime = Math.max(maxTime, tahoeHistory.stream().mapToDouble(DataPoint::timeSec).max().orElse(1.0));
        }

        double maxCwnd = 10.0;
        if (renoHistory != null) {
            maxCwnd = Math.max(maxCwnd, renoHistory.stream().mapToDouble(DataPoint::cwndMss).max().orElse(10.0));
        }
        if (tahoeHistory != null) {
            maxCwnd = Math.max(maxCwnd, tahoeHistory.stream().mapToDouble(DataPoint::cwndMss).max().orElse(10.0));
        }
        maxCwnd *= 1.15;

        if (tahoeHistory != null && !tahoeHistory.isEmpty()) {
            g.setColor(new Color(46, 204, 113));
            g.setStroke(new BasicStroke(2.0f));
            int prevX = -1, prevY = -1;
            for (DataPoint dp : tahoeHistory) {
                int x = padLeft + (int) ((dp.timeSec() / maxTime) * plotW);
                int y = padTop + plotH - (int) ((dp.cwndMss() / maxCwnd) * plotH);
                if (prevX != -1) g.drawLine(prevX, prevY, x, y);
                prevX = x;
                prevY = y;
            }
        }

        if (renoHistory != null && !renoHistory.isEmpty()) {
            g.setColor(new Color(52, 152, 219));
            g.setStroke(new BasicStroke(2.0f));
            int prevX = -1, prevY = -1;
            for (DataPoint dp : renoHistory) {
                int x = padLeft + (int) ((dp.timeSec() / maxTime) * plotW);
                int y = padTop + plotH - (int) ((dp.cwndMss() / maxCwnd) * plotH);
                if (prevX != -1) g.drawLine(prevX, prevY, x, y);
                prevX = x;
                prevY = y;
            }
        }

        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.setColor(new Color(44, 62, 80));
        g.drawString("Congestion Control Comparison: TCP Reno vs TCP Tahoe", padLeft, 35);

        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.setColor(new Color(52, 152, 219));
        g.fillRect(width - 240, 25, 15, 8);
        g.drawString("TCP Reno", width - 220, 33);

        g.setColor(new Color(46, 204, 113));
        g.fillRect(width - 130, 25, 15, 8);
        g.drawString("TCP Tahoe", width - 110, 33);

        g.setColor(Color.DARK_GRAY);
        g.drawString("Time (seconds)", padLeft + plotW / 2 - 40, height - 20);
        g.drawString("cwnd (MSS)", 20, padTop - 10);

        g.dispose();
        ImageIO.write(image, "PNG", outputPng.toFile());
    }
}
