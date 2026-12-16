package congestion;

import congestion.CongestionController.CwndSample;
import congestion.CongestionController.Event;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

public class CwndPlotter {

    private static final int WIDTH = 1000;
    private static final int HEIGHT = 600;
    private static final int PAD_LEFT = 80;
    private static final int PAD_RIGHT = 40;
    private static final int PAD_TOP = 65;
    private static final int PAD_BOTTOM = 70;

    public static void savePlot(List<CwndSample> samples, String outputPath) throws IOException {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = image.createGraphics();

        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);


            g2.setColor(Color.WHITE);
            g2.fillRect(0, 0, WIDTH, HEIGHT);

            int plotW = WIDTH - PAD_LEFT - PAD_RIGHT;
            int plotH = HEIGHT - PAD_TOP - PAD_BOTTOM;


            g2.setColor(new Color(30, 30, 30));
            g2.setFont(new Font("SansSerif", Font.BOLD, 18));
            String title = "TCP Reno Congestion Control (cwnd vs Time)";
            int titleW = g2.getFontMetrics().stringWidth(title);
            g2.drawString(title, (WIDTH - titleW) / 2, 36);

            if (samples == null || samples.isEmpty()) {
                g2.setFont(new Font("SansSerif", Font.PLAIN, 14));
                g2.drawString("No cwnd samples recorded.", WIDTH / 2 - 90, HEIGHT / 2);
                writePng(image, outputPath);
                return;
            }

            long maxTimeMs = 1L;
            double maxY = 4.0;
            for (CwndSample s : samples) {
                if (s.timeMs() > maxTimeMs) maxTimeMs = s.timeMs();
                if (s.cwnd() > maxY) maxY = s.cwnd();
                if (s.ssthresh() > maxY) maxY = s.ssthresh();
            }

            maxY = Math.ceil(maxY * 1.1);

            boolean useIndexAsX = (samples.get(samples.size() - 1).timeMs() == 0L && samples.size() > 1);
            double maxX = useIndexAsX ? (samples.size() - 1) : (double) maxTimeMs;


            drawGridAndAxes(g2, plotW, plotH, maxX, maxY, useIndexAsX);


            Stroke dashed = new BasicStroke(
                    1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10.0f, new float[]{7.0f, 5.0f}, 0.0f
            );
            g2.setStroke(dashed);
            g2.setColor(new Color(230, 126, 34));
            drawSeries(g2, samples, plotW, plotH, maxX, maxY, useIndexAsX, false);


            g2.setStroke(new BasicStroke(2.5f));
            g2.setColor(new Color(30, 100, 210));
            drawSeries(g2, samples, plotW, plotH, maxX, maxY, useIndexAsX, true);


            drawEventMarkers(g2, samples, plotW, plotH, maxX, maxY, useIndexAsX);


            drawLegend(g2);

            writePng(image, outputPath);
        } finally {
            g2.dispose();
        }
    }

    private static void drawGridAndAxes(Graphics2D g2, int plotW, int plotH,
                                        double maxX, double maxY, boolean useIndexAsX) {
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();

        int yTicks = 6;
        int xTicks = 8;


        for (int i = 0; i <= yTicks; i++) {
            double val = (maxY / yTicks) * i;
            int y = PAD_TOP + plotH - (int) Math.round((val / maxY) * plotH);

            g2.setColor(new Color(230, 230, 230));
            g2.setStroke(new BasicStroke(1f));
            g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);

            g2.setColor(new Color(60, 60, 60));
            String label = String.format("%.1f", val);
            g2.drawString(label, PAD_LEFT - fm.stringWidth(label) - 10, y + 4);
        }


        for (int i = 0; i <= xTicks; i++) {
            double val = (maxX / xTicks) * i;
            int x = PAD_LEFT + (int) Math.round((val / maxX) * plotW);

            g2.setColor(new Color(230, 230, 230));
            g2.setStroke(new BasicStroke(1f));
            g2.drawLine(x, PAD_TOP, x, PAD_TOP + plotH);

            g2.setColor(new Color(60, 60, 60));
            String label = String.valueOf((long) Math.round(val));
            g2.drawString(label, x - fm.stringWidth(label) / 2, PAD_TOP + plotH + 20);
        }


        g2.setColor(new Color(50, 50, 50));
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawLine(PAD_LEFT, PAD_TOP, PAD_LEFT, PAD_TOP + plotH);
        g2.drawLine(PAD_LEFT, PAD_TOP + plotH, PAD_LEFT + plotW, PAD_TOP + plotH);


        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        String xLabel = useIndexAsX ? "Event Index" : "Time (ms)";
        int xLabelW = g2.getFontMetrics().stringWidth(xLabel);
        g2.drawString(xLabel, PAD_LEFT + (plotW - xLabelW) / 2, HEIGHT - 20);


        Graphics2D gRot = (Graphics2D) g2.create();
        gRot.rotate(-Math.PI / 2.0);
        String yLabel = "Window Size (MSS / segments)";
        int yLabelW = gRot.getFontMetrics().stringWidth(yLabel);
        gRot.drawString(yLabel, -(PAD_TOP + (plotH + yLabelW) / 2), 24);
        gRot.dispose();
    }

    private static void drawSeries(Graphics2D g2, List<CwndSample> samples,
                                   int plotW, int plotH, double maxX, double maxY,
                                   boolean useIndexAsX, boolean plotCwnd) {
        for (int i = 1; i < samples.size(); i++) {
            CwndSample prev = samples.get(i - 1);
            CwndSample curr = samples.get(i);

            double x1 = PAD_LEFT + ((useIndexAsX ? (i - 1) : prev.timeMs()) / maxX) * plotW;
            double x2 = PAD_LEFT + ((useIndexAsX ? i : curr.timeMs()) / maxX) * plotW;
            double v1 = plotCwnd ? prev.cwnd() : prev.ssthresh();
            double v2 = plotCwnd ? curr.cwnd() : curr.ssthresh();
            double y1 = PAD_TOP + plotH - (v1 / maxY) * plotH;
            double y2 = PAD_TOP + plotH - (v2 / maxY) * plotH;

            g2.draw(new Line2D.Double(x1, y1, x2, y2));
        }
    }

    private static void drawEventMarkers(Graphics2D g2, List<CwndSample> samples,
                                         int plotW, int plotH, double maxX, double maxY,
                                         boolean useIndexAsX) {
        for (int i = 0; i < samples.size(); i++) {
            CwndSample s = samples.get(i);
            if (s.event() != Event.TIMEOUT && s.event() != Event.TRIPLE_DUP_ACK) {
                continue;
            }
            int x = PAD_LEFT + (int) Math.round(((useIndexAsX ? i : s.timeMs()) / maxX) * plotW);
            int y = PAD_TOP + plotH - (int) Math.round((s.cwnd() / maxY) * plotH);

            if (s.event() == Event.TIMEOUT) {
                g2.setColor(new Color(210, 40, 40));
                g2.fillOval(x - 4, y - 4, 8, 8);
            } else {
                g2.setColor(new Color(142, 68, 173));
                int[] xs = {x, x - 5, x + 5};
                int[] ys = {y - 5, y + 4, y + 4};
                g2.fillPolygon(xs, ys, 3);
            }
        }
    }

    private static void drawLegend(Graphics2D g2) {
        int boxW = 165;
        int boxH = 92;
        int x = WIDTH - PAD_RIGHT - boxW - 12;
        int y = PAD_TOP + 10;

        g2.setColor(new Color(255, 255, 255, 230));
        g2.fillRect(x, y, boxW, boxH);
        g2.setColor(new Color(180, 180, 180));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRect(x, y, boxW, boxH);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));


        g2.setColor(new Color(30, 100, 210));
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawLine(x + 12, y + 20, x + 36, y + 20);
        g2.setColor(Color.DARK_GRAY);
        g2.drawString("cwnd", x + 44, y + 24);


        g2.setColor(new Color(230, 126, 34));
        g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10f, new float[]{6f, 4f}, 0f));
        g2.drawLine(x + 12, y + 40, x + 36, y + 40);
        g2.setColor(Color.DARK_GRAY);
        g2.drawString("ssthresh", x + 44, y + 44);


        g2.setColor(new Color(210, 40, 40));
        g2.fillOval(x + 20, y + 56, 8, 8);
        g2.setColor(Color.DARK_GRAY);
        g2.drawString("Timeout", x + 44, y + 64);


        g2.setColor(new Color(142, 68, 173));
        g2.fillPolygon(new int[]{x + 24, x + 19, x + 29}, new int[]{y + 74, y + 83, y + 83}, 3);
        g2.setColor(Color.DARK_GRAY);
        g2.drawString("3-Dup-ACK", x + 44, y + 83);
    }

    private static void writePng(BufferedImage image, String outputPath) throws IOException {
        File outFile = new File(outputPath);
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        ImageIO.write(image, "png", outFile);
    }
}