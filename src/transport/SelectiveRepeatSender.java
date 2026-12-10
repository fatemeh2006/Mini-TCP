package transport;

import congestion.CongestionController;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.net.InetAddress;
import java.nio.file.Path;

/** مالک: [نفر ۲] | فاز ۲ (B2 - حالت sr) */
public class SelectiveRepeatSender implements TransferStrategy {
    /**
     * TODO [نفر ۲ - فاز ۲ B2]:
     * - نگهداری تایمر مستقل برای هر بسته داخل پنجره ارسال
     * - علامت‌گذاری ACK مستقل برای هر شماره ترتیب
     * - در Timeout هر بسته، ارسال مجدد *فقط* همان بسته گم‌شده (نه کل پنجره)
     * - جلو بردن send_base به محض تصدیق شدن پیوسته بسته‌های ابتدای پنجره
     */
    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
                        InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
                        CongestionController cc, FlowController flowController,
                        TransferStats stats, MetricsListener listener) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۲ - فاز ۲]");
    }
}