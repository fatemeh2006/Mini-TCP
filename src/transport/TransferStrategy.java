package transport;

import congestion.CongestionController;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.net.InetAddress;
import java.nio.file.Path;

/** قرارداد مشترک همه الگوریتم‌های ارسال: Raw، Stop-and-Wait، GBN و SR */
public interface TransferStrategy {
    /**
     * ارسال تمام قطعات فایل از firstDataSeqNum (= ISN + 1) به بعد.
     * خروجی: شماره nextSeqNum بعدی برای ارسال بسته FIN توسط ConnectionManager.
     */
    int sendFile(
            Path filePath,
            int firstDataSeqNum,
            UnreliableChannel channel,
            InetAddress receiverHost,
            int receiverPort,
            RttEstimator rttEstimator,
            CongestionController cc,       // در raw و stop_and_wait می‌تواند null باشد
            FlowController flowController, // در فاز ۱ مقدار FlowController.unlimited() پاس داده می‌شود
            TransferStats stats,
            MetricsListener listener
    ) throws Exception;
}