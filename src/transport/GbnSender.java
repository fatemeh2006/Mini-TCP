package transport;

import congestion.CongestionController;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.net.InetAddress;
import java.nio.file.Path;

/** مالک: [نفر ۲] | فاز ۱ (M5 - تست‌های T2, T5, T6, T7) */
public class GbnSender implements TransferStrategy {
    /**
     * TODO [نفر ۲]:
     * - ارسال پنجره‌ای تا سقف effectiveWindow = min(cc.getCwndBytes(), flowController.getRwndBytes())
     * - تایمر واحد روی قدیمی‌ترین بسته تصدیق‌نشده (send_base)
     * - Timeout: صدا زدن cc.onTimeout() و ارسال مجدد کل پنجره
     * - ۳ عدد Dup ACK: صدا زدن cc.onTripleDupAck() و ارسال مجدد فوری send_base (Fast Retransmit)
     * - Dup ACK بعدی در Fast Recovery: صدا زدن cc.onAdditionalDupAck()
     * - ACK جدید: صدا زدن cc.onNewAck(ackedBytes) و ثبت SampleRTT (اگر بسته Retransmit نشده)
     * - اطلاع‌رسانی تغییرات پنجره به listener.onCwndChanged(...)
     */
    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
                        InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
                        CongestionController cc, FlowController flowController,
                        TransferStats stats, MetricsListener listener) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۲]");
    }
}