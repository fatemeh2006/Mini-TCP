package congestion;

import java.util.ArrayList;
import java.util.List;

public class TcpRenoController implements CongestionController {

    public static final double DEFAULT_INITIAL_SSTHRESH = 16.0;

    private final double initialSsthresh;
    private double cwnd;
    private double ssthresh;
    private int dupAckCount;
    private State state;

    private long startTimeMs;
    private final List<CwndSample> history = new ArrayList<>();

    public TcpRenoController() {
        this(DEFAULT_INITIAL_SSTHRESH);
    }

    public TcpRenoController(double initialSsthresh) {
        this.initialSsthresh = Math.max(2.0, initialSsthresh);
        reset();
    }

    @Override
    public synchronized void reset() {
        this.cwnd = 1.0;
        this.ssthresh = this.initialSsthresh;
        this.dupAckCount = 0;
        this.state = State.SLOW_START;
        this.startTimeMs = System.currentTimeMillis();
        this.history.clear();
        recordSample(Event.INIT);
    }

    @Override
    public synchronized void onNewAck() {
        switch (state) {
            case SLOW_START -> {
                cwnd += 1.0;
                dupAckCount = 0;
                if (cwnd >= ssthresh) {
                    state = State.CONGESTION_AVOIDANCE;
                }
            }
            case CONGESTION_AVOIDANCE -> {
                cwnd += 1.0 / cwnd;
                dupAckCount = 0;
            }
            case FAST_RECOVERY -> {
                cwnd = ssthresh;
                dupAckCount = 0;
                state = State.CONGESTION_AVOIDANCE;
            }
        }
        recordSample(Event.NEW_ACK);
    }

    @Override
    public synchronized boolean onDupAck() {
        if (state == State.FAST_RECOVERY) {
            cwnd += 1.0;
            dupAckCount++;
            recordSample(Event.DUP_ACK);
            return false;
        }

        dupAckCount++;
        if (dupAckCount == 3) {
            enterFastRecovery();
            return true;
        }
        return false;
    }

    @Override
    public synchronized void onTripleDupAck() {
        if (state != State.FAST_RECOVERY) {
            enterFastRecovery();
        }
    }

    @Override
    public synchronized void onTimeout() {
        ssthresh = Math.max(2.0, cwnd / 2.0);
        cwnd = 1.0;
        dupAckCount = 0;
        state = State.SLOW_START;
        recordSample(Event.TIMEOUT);
    }

    private void enterFastRecovery() {
        ssthresh = Math.max(2.0, cwnd / 2.0);
        cwnd = ssthresh + 3.0;
        dupAckCount = 3;
        state = State.FAST_RECOVERY;
        recordSample(Event.TRIPLE_DUP_ACK);
    }

    private void recordSample(Event event) {
        long elapsedMs = Math.max(0L, System.currentTimeMillis() - startTimeMs);
        history.add(new CwndSample(elapsedMs, cwnd, ssthresh, state, event));
    }

    @Override
    public synchronized double getCwnd() {
        return cwnd;
    }

    @Override
    public synchronized double getSsthresh() {
        return ssthresh;
    }

    @Override
    public synchronized int getWindowSize() {
        return Math.max(1, (int) Math.floor(cwnd));
    }

    public synchronized int getEffectiveWindow(int rwndPackets) {
        return Math.max(1, Math.min(getWindowSize(), Math.max(1, rwndPackets)));
    }

    @Override
    public synchronized State getState() {
        return state;
    }

    @Override
    public synchronized List<CwndSample> getHistory() {
        return new ArrayList<>(history);
    }
}