package transport;

import model.Packet;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import net.UnreliableChannel.ReceivedDatagram;
import congestion.CongestionController;
import ui.MetricsListener;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;

public class StopAndWaitSender implements TransferStrategy {

    @Override
    public int sendFile(Path filePath, int firstDataSeqNum, UnreliableChannel channel,
            InetAddress receiverHost, int receiverPort, RttEstimator rttEstimator,
            CongestionController cc, FlowController flowController,
            TransferStats stats, MetricsListener listener) throws Exception {

        int seqNum = firstDataSeqNum;
        byte[] buffer = new byte[Packet.DEFAULT_MSS];

        try (InputStream in = Files.newInputStream(filePath)) {
            int bytesRead;

            while ((bytesRead = in.read(buffer)) != -1) {
                
                if (flowController != null && flowController.isZeroWindow()) {
                    flowController.waitForWindowOpen(channel, receiverHost.getHostAddress(), receiverPort, seqNum, 1000);
                }

                byte[] payload;
                if (bytesRead == buffer.length) {
                    payload = buffer.clone();
                } else {
                    payload = new byte[bytesRead];
                    System.arraycopy(buffer, 0, payload, 0, bytesRead);
                }

                Packet packet = new Packet(seqNum, 0, Packet.FLAG_DATA, 0, payload);

                boolean acked = false;
                boolean isRetransmission = false;

                while (!acked) {
                    int rto = (rttEstimator != null) ? (int) rttEstimator.getRtoMs() : 500;
                    long sendTime = System.currentTimeMillis();

                    channel.send(packet, receiverHost, receiverPort, true);

                    if (stats != null) {
                        stats.packetsSent++;
                        if (isRetransmission) {
                            stats.retransmissions++;
                        }
                    }

                    try {
                        ReceivedDatagram datagram = channel.receive(rto);

                        if (datagram != null && datagram.checksumValid()) {
                            Packet ackPacket = datagram.packet();
                            boolean isAck = (ackPacket.getFlags() & Packet.FLAG_ACK) != 0;

                            if (isAck && ackPacket.getAckNum() == seqNum) {
                                acked = true;

                             
                                if (flowController != null) {
                                    flowController.updateRwnd(ackPacket.getWindow());
                                }

                              
                                if (!isRetransmission && rttEstimator != null) {
                                    double sampleRtt = (double) (System.currentTimeMillis() - sendTime);
                                    rttEstimator.recordSample(sampleRtt);
                                }
                            }
                        }
                    } catch (SocketTimeoutException e) {
                        if (stats != null) {
                            stats.timeouts++;
                        }
                        if (rttEstimator != null) {
                            rttEstimator.onTimeout();
                        }
                        isRetransmission = true;
                    }
                }

                seqNum++;
            }
        }

        return seqNum;
    }
}
