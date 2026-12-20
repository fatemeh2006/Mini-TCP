package transport;

import congestion.CongestionController;
import model.Packet;
import model.TransferMode;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.io.InputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class StopAndWaitSender implements TransferStrategy {

    @Override
    public int sendFile(
            Path filePath,
            int firstDataSeqNum,
            UnreliableChannel channel,
            InetAddress receiverHost,
            int receiverPort,
            RttEstimator rttEstimator,
            CongestionController cc,
            FlowController flowController,
            TransferStats stats,
            MetricsListener listener
    ) throws Exception {

        long fileSizeBytes = Files.size(filePath);
        String fileName = filePath.getFileName().toString();
        
        long startTimeNs = System.nanoTime();
        int currentSeq = firstDataSeqNum;
        int packetsSent = 0;
        int retransmissions = 0;
        int timeouts = 0;

        try (InputStream in = Files.newInputStream(filePath)) {
            byte[] buffer = new byte[Packet.DEFAULT_MSS];
            int bytesRead;

            while ((bytesRead = in.read(buffer)) != -1) {
                byte[] chunk = (bytesRead == buffer.length) ? buffer : Arrays.copyOf(buffer, bytesRead);
                
                int advertisedWindow = (flowController != null) ? flowController.getRwndBytes() : 64;

                Packet dataPkt = new Packet(
                        currentSeq,
                        0,
                        Packet.FLAG_DATA,
                        advertisedWindow,
                        chunk
                );

                boolean acked = false;
                while (!acked) {
                    channel.send(dataPkt, receiverHost, receiverPort, true);
                    packetsSent++;
                    if (listener != null) {
                        listener.onPacketSent(currentSeq, chunk.length);
                    }

                    int timeoutMs = (rttEstimator != null) ? Math.max((int) rttEstimator.getRtoMs(), 200) : 1000;
                    long sendTimeNs = System.nanoTime();

                    try {
                        UnreliableChannel.ReceivedDatagram rcvd = channel.receive(timeoutMs);

                        if (rcvd != null && rcvd.checksumValid()) {
                            Packet ackPkt = rcvd.packet();
                            if (ackPkt.hasFlag(Packet.FLAG_ACK) && ackPkt.getAckNum() == currentSeq + 1) {
                                acked = true;
                                if (rttEstimator != null) {
                                    double sampleRttMs = (System.nanoTime() - sendTimeNs) / 1_000_000.0;
                                    rttEstimator.recordSample(sampleRttMs);
                                    if (listener != null) {
                                        listener.onRttSample(sampleRttMs, rttEstimator.getEstRttMs(), (double) rttEstimator.getRtoMs());
                                    }
                                }
                                if (listener != null) {
                                    listener.onPacketAcked(ackPkt.getAckNum());
                                }
                            }
                        }
                    } catch (Exception e) {
                        timeouts++;
                        retransmissions++;
                        if (rttEstimator != null) {
                            rttEstimator.onTimeout();
                        }
                        if (listener != null) {
                            listener.onPacketLoss(currentSeq, "Timeout (Stop-and-Wait)");
                        }
                    }
                }
                currentSeq++;
            }
        }

        long totalTimeNs = System.nanoTime() - startTimeNs;
        double completionSec = totalTimeNs / 1_000_000_000.0;

        if (stats != null) {
            stats.mode = TransferMode.STOP_AND_WAIT;
            stats.status = TransferStats.Status.OK;
            stats.fileName = fileName;
            stats.fileSizeBytes = fileSizeBytes;
            stats.packetsSent = packetsSent;
            stats.retransmissions = retransmissions;
            stats.timeouts = timeouts;
            stats.completionTimeSec = completionSec;
            stats.throughputKiBs = completionSec > 0 ? (fileSizeBytes / 1024.0) / completionSec : 0.0;
            stats.goodputKiBs = stats.throughputKiBs;
            if (rttEstimator != null) {
                stats.finalEstRttMs = rttEstimator.getEstRttMs();
                stats.finalRtoMs = (double) rttEstimator.getRtoMs();
            }
        }

        return currentSeq;
    }
}
