package congestion;

import java.util.List;

public interface CongestionController {

    enum State {
        SLOW_START,
        CONGESTION_AVOIDANCE,
        FAST_RECOVERY
    }

    enum Event {
        INIT,
        NEW_ACK,
        DUP_ACK,
        TRIPLE_DUP_ACK,
        TIMEOUT
    }

    record CwndSample(long timeMs, double cwnd, double ssthresh, State state, Event event) {}

    void onNewAck();

    boolean onDupAck();

    void onTripleDupAck();
    void onTimeout();

    double getCwnd();

    double getSsthresh();

    int getWindowSize();

    State getState();

    List<CwndSample> getHistory();

    void reset();
}