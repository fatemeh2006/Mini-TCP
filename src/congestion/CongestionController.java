package congestion;

/** قرارداد مشترک بین TcpRenoController (فاز ۱) و TcpTahoeController (فاز ۲) */
public interface CongestionController {
    enum State { SLOW_START, CONGESTION_AVOIDANCE, FAST_RECOVERY }

    int getCwndBytes();
    int getSsthreshBytes();
    int getCwndPackets(); // max(1, cwndBytes / Packet.DEFAULT_MSS)
    State getState();

    void onNewAck(int ackedBytes);
    void onTripleDupAck();
    void onAdditionalDupAck();
    void onTimeout();

    String getAlgorithmName(); // "Reno" یا "Tahoe"
}