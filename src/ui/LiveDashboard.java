package ui;

import congestion.CongestionController;

import javax.swing.*;
import java.awt.*;

public class LiveDashboard extends JFrame implements MetricsListener {

    private final JLabel cwndLabel = new JLabel("CWND: -");
    private final JLabel stateLabel = new JLabel("State: -");
    private final JLabel rttLabel = new JLabel("RTT: - ms | EstRTT: - ms | RTO: - ms");
    private final JLabel throughputLabel = new JLabel("Throughput: - KiB/s");

    public LiveDashboard() {
        super("Mini-TCP Live Dashboard");
        setLayout(new GridLayout(4, 1, 10, 10));
        setSize(400, 200);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        add(cwndLabel);
        add(stateLabel);
        add(rttLabel);
        add(throughputLabel);
    }

    public void display() {
        SwingUtilities.invokeLater(() -> setVisible(true));
    }

    @Override
    public void onCwndChanged(double oldCwnd, double newCwnd, double ssthresh,
                              CongestionController.State state, String reason) {
        SwingUtilities.invokeLater(() -> {
            cwndLabel.setText(String.format("CWND: %.2f (ssthresh: %.1f)", newCwnd, ssthresh));
            stateLabel.setText("State: " + state + " (" + reason + ")");
        });
    }

    @Override
    public void onPacketSent(int seqNum, int sizeBytes) {}

    @Override
    public void onPacketAcked(int ackNum) {}

    @Override
    public void onPacketLoss(int seqNum, String reason) {}

    @Override
    public void onRttSample(double sampleRttMs, double estRttMs, double rtoMs) {
        SwingUtilities.invokeLater(() ->
                rttLabel.setText(String.format("RTT: %.1f ms | EstRTT: %.1f ms | RTO: %.1f ms",
                        sampleRttMs, estRttMs, rtoMs)));
    }

    @Override
    public void onThroughputSample(double elapsedSec, double throughputKiBps) {
        SwingUtilities.invokeLater(() ->
                throughputLabel.setText(String.format("Throughput: %.2f KiB/s", throughputKiBps)));
    }
}
