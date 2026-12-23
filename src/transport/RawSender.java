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

public class RawSender implements TransferStrategy {

    @Override
    public int sendFile(Path filePath,
                        int firstDataSeqNum,
                        UnreliableChannel channel,
                        InetAddress receiverHost,
                        int receiverPort,
                        RttEstimator rttEstimator,
                        CongestionController cc,
                        FlowController flowController,
                        TransferStats stats,
                        MetricsListener listener) throws Exception {

        long fileSizeBytes = Files.size(filePath);
        String fileName = filePath.getFileName().toString();
        long startTimeNs = System.nanoTime();
        int seqNum = firstDataSeqNum;
        int packetsSent = 0;

        byte[] buffer = new byte[Packet.DEFAULT_MSS];

        try (InputStream in = Files.newInputStream(filePath)) {
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                byte[] payload;
                if (bytesRead == buffer.length) {
                    payload = buffer.clone();
                } else {
                    payload = new byte[bytesRead];
                    System.arraycopy(buffer, 0, payload, 0, bytesRead);
                }

                Packet packet = new Packet(seqNum, 0, Packet.FLAG_DATA, 0, payload);
                channel.send(packet, receiverHost, receiverPort, true);
                packetsSent++;
                if (listener != null) {
                    listener.onPacketSent(seqNum, payload.length);
                }
                seqNum++;
                if (packetsSent % 32 == 0) Thread.sleep(1);
            }
        }

        channel.flushPending();
        double completionSec = (System.nanoTime() - startTimeNs) / 1_000_000_000.0;

        if (stats != null) {
            stats.mode = TransferMode.RAW;
            stats.status = TransferStats.Status.OK;
            stats.fileName = fileName;
            stats.fileSizeBytes = fileSizeBytes;
            stats.packetsSent = packetsSent;
            stats.retransmissions = 0;
            stats.timeouts = 0;
            stats.completionTimeSec = completionSec;
            stats.throughputKiBs = completionSec > 0
                    ? ((packetsSent * (double) Packet.DEFAULT_MSS) / 1024.0) / completionSec
                    : 0.0;
            stats.goodputKiBs = stats.throughputKiBs;
        }

        return seqNum;
    }
}
