package ui;

import congestion.CongestionController;

public interface MetricsListener {

    void onCwndChanged(double elapsedSec, double cwndBytes, double ssthreshBytes,
                       CongestionController.State state, String eventTag);

    void onPacketSent(int seqNum, int sizeBytes);

    void onPacketAcked(int ackNum);

    void onPacketLoss(int seqNum, String reason);

    void onRttSample(double sampleRttMs, double estRttMs, double rtoMs);

    void onThroughputSample(double elapsedSec, double throughputKiBps);
}
