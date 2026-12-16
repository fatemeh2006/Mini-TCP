package transport;

import model.Packet;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import congestion.CongestionController;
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

        int seqNum = firstDataSeqNum;
      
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

               
                if (stats != null) {
                    stats.packetsSent++;
                }

                seqNum++;
            }
        }

       
        return seqNum;
    }
}
