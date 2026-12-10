package transport;

import congestion.CongestionController;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.net.InetAddress;
import java.nio.file.Path;

/** مالک: [نفر ۱] | فاز ۱ (حالت raw برای تست T1) */
public class RawSender implements TransferStrategy {
    /** TODO [نفر ۱]: ارسال تک‌باره هر قطعه بدون انتظار برای ACK و سپس channel.flushPending() */
    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
                        InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
                        CongestionController cc, FlowController flowController,
                        TransferStats stats, MetricsListener listener) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }
}