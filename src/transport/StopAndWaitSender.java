package transport;

import congestion.CongestionController;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.net.InetAddress;
import java.nio.file.Path;

/** مالک: [نفر ۱] | فاز ۱ (M4 - تست‌های T3 و T4) */
public class StopAndWaitSender implements TransferStrategy {
    /** TODO [نفر ۱]: ارسال تک‌بسته، روشن کردن تایمر با rttEstimator.getRtoMs() و ارسال مجدد در Timeout */
    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
                        InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
                        CongestionController cc, FlowController flowController,
                        TransferStats stats, MetricsListener listener) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }
}