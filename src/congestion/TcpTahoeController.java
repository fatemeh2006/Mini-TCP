package congestion;

import model.Packet;

/** مالک: [نفر ۳] | فاز ۲ (B3 - مقایسه با دستور compare_cc) */
public class TcpTahoeController extends TcpRenoController {

    public TcpTahoeController() {
        super(Packet.DEFAULT_MSS, 16 * Packet.DEFAULT_MSS);
    }

    @Override
    public String getAlgorithmName() { return "Tahoe"; }

    /**
     * TODO [نفر ۳ - فاز ۲ B3]:
     * تفاوت اصلی با Reno: در ۳ عدد Duplicate ACK وارد Fast Recovery نمی‌شود؛
     * دقیقاً مانند Timeout رفتار می‌کند: ssthresh = max(cwnd/2, MSS)، cwnd = 1*MSS و بازگشت به SLOW_START.
     */
    @Override
    public void onTripleDupAck() {
        throw new UnsupportedOperationException("TODO [نفر ۳ - فاز ۲]");
    }
}