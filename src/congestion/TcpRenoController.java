package congestion;

import model.Packet;

/** مالک: [نفر ۳] | فاز ۱ (M6 - تست‌های T7, T8) */
public class TcpRenoController implements CongestionController {
    protected final int mss;
    protected double cwndBytes;
    protected int ssthreshBytes;
    protected State state;

    public TcpRenoController() {
        this(Packet.DEFAULT_MSS, 16 * Packet.DEFAULT_MSS);
    }

    public TcpRenoController(int mss, int initialSsthreshBytes) {
        this.mss = mss;
        this.cwndBytes = mss;
        this.ssthreshBytes = initialSsthreshBytes;
        this.state = State.SLOW_START;
    }

    @Override public int getCwndBytes() { return (int) cwndBytes; }
    @Override public int getSsthreshBytes() { return ssthreshBytes; }
    @Override public int getCwndPackets() { return Math.max(1, (int) (cwndBytes / mss)); }
    @Override public State getState() { return state; }
    @Override public String getAlgorithmName() { return "Reno"; }

    /** TODO [نفر ۳]: Slow Start (cwnd += MSS)، CA (cwnd += MSS*MSS/cwnd)، خروج از Fast Recovery (cwnd = ssthresh) */
    @Override
    public void onNewAck(int ackedBytes) {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /** TODO [نفر ۳]: ssthresh = max(cwnd/2, MSS)، cwnd = ssthresh + 3*MSS، ورود به FAST_RECOVERY */
    @Override
    public void onTripleDupAck() {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /** TODO [نفر ۳]: در حالت FAST_RECOVERY مقدار cwnd += MSS */
    @Override
    public void onAdditionalDupAck() {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /** TODO [نفر ۳]: ssthresh = max(cwnd/2, MSS)، cwnd = 1*MSS، بازگشت به SLOW_START */
    @Override
    public void onTimeout() {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }
}