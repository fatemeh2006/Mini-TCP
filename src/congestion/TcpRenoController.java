package congestion;

import model.Packet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TcpRenoController implements CongestionController {

    protected double cwnd;
    protected double ssthresh;
    protected State state;
    protected int dupAckCount;
    protected final List<CwndSample> history;

    public TcpRenoController(double initialSsthresh) {
        this.cwnd = 1.0;
        this.ssthresh = initialSsthresh;
        this.state = State.SLOW_START;
        this.dupAckCount = 0;
        this.history = new ArrayList<>();
        recordSample(Event.INIT);
    }

    // سازنده مورد نیاز بر اساس MSS و بایت‌های اولیه ssthresh
    public TcpRenoController(int mss, int initialSsthreshBytes) {
        this(initialSsthreshBytes / (double) Math.max(1, mss));
    }

    @Override
    public synchronized void onNewAck() {
        dupAckCount = 0;
        if (state == State.SLOW_START) {
            cwnd += 1.0;
            if (cwnd >= ssthresh) {
                state = State.CONGESTION_AVOIDANCE;
            }
        } else if (state == State.CONGESTION_AVOIDANCE) {
            cwnd += 1.0 / cwnd;
        } else if (state == State.FAST_RECOVERY) {
            cwnd = ssthresh;
            state = State.CONGESTION_AVOIDANCE;
        }
        recordSample(Event.NEW_ACK);
    }

    // متد آورلود کمکی برای دریافت بایت‌ها
    public synchronized void onNewAck(int ackedBytes) {
        int ackedPackets = Math.max(1, (ackedBytes + Packet.DEFAULT_MSS - 1) / Packet.DEFAULT_MSS);
        for (int i = 0; i < ackedPackets; i++) {
            onNewAck();
        }
    }

    @Override
    public synchronized boolean onDupAck() {
        dupAckCount++;
        if (state == State.FAST_RECOVERY) {
            cwnd += 1.0;
            recordSample(Event.DUP_ACK);
            return false;
        }
        if (dupAckCount == 3) {
            onTripleDupAck();
            return true;
        }
        recordSample(Event.DUP_ACK);
        return false;
    }

    public synchronized void onAdditionalDupAck() {
        if (state == State.FAST_RECOVERY) {
            cwnd += 1.0;
            dupAckCount++;
            recordSample(Event.DUP_ACK);
        }
    }

    @Override
    public synchronized void onTripleDupAck() {
        ssthresh = Math.max(2.0, cwnd / 2.0);
        cwnd = ssthresh + 3.0;
        state = State.FAST_RECOVERY;
        recordSample(Event.TRIPLE_DUP_ACK);
    }

    @Override
    public synchronized void onTimeout() {
        ssthresh = Math.max(2.0, cwnd / 2.0);
        cwnd = 1.0;
        dupAckCount = 0;
        state = State.SLOW_START;
        recordSample(Event.TIMEOUT);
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
        return (int) Math.floor(cwnd);
    }

    @Override
    public synchronized State getState() {
        return state;
    }

    @Override
    public synchronized List<CwndSample> getHistory() {
        return Collections.unmodifiableList(new ArrayList<>(history));
    }

    @Override
    public synchronized void reset() {
        cwnd = 1.0;
        dupAckCount = 0;
        state = State.SLOW_START;
        recordSample(Event.INIT);
    }

    protected void recordSample(Event event) {
        history.add(new CwndSample(System.currentTimeMillis(), cwnd, ssthresh, state, event));
    }
}
