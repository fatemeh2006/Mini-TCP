package transport;

import congestion.CongestionController;
import model.Packet;
import model.TransferStats;
import net.FlowController;
import net.UnreliableChannel;
import ui.MetricsListener;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class GbnSender implements TransferStrategy {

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

        byte[] fileBytes = Files.readAllBytes(filePath);
        int mss = Packet.DEFAULT_MSS;
        List<byte[]> chunks = splitIntoChunks(fileBytes, mss);
        int totalChunks = chunks.size();

        long t0 = System.currentTimeMillis();
        int base = 0;
        int nextSeqNum = 0;
        int dupAckCount = 0;
        int lastAckSeq = -1;

        if (stats != null) {
            stats.fileSizeBytes = fileBytes.length;
        }

        reportCwnd(listener, cc, t0, mss, "INIT");

        while (base < totalChunks) {
           
            int rwndBytes = (flowController != null) ? flowController.getRwndBytes() : Integer.MAX_VALUE;
            int rwndPackets = Math.max(1, rwndBytes / mss);
            int cwndPackets = (cc != null) ? Math.max(1, cc.getWindowSize()) : totalChunks;
            int window = Math.min(cwndPackets, rwndPackets);

            
            while (nextSeqNum < base + window && nextSeqNum < totalChunks) {
                if (flowController != null && flowController.isZeroWindow()) {
                    flowController.waitForWindowOpen(
                            channel,
                            receiverHost.getHostAddress(),
                            receiverPort,
                            firstDataSeqNum + (nextSeqNum * mss),
                            1000
                    );
                }

                byte[] chunk = chunks.get(nextSeqNum);
                int seqNum = firstDataSeqNum + (nextSeqNum * mss);
                Packet pkt = new Packet(seqNum, 0, Packet.FLAG_DATA, 0, chunk);

                long sendTime = System.currentTimeMillis();
                channel.send(pkt, receiverHost, receiverPort, false);

                if (stats != null) {
                    stats.packetsSent++;
                }

                nextSeqNum++;
            }

          
            int timeoutMs = (rttEstimator != null) ? (int) rttEstimator.getRtoMs() : 1000;
            UnreliableChannel.ReceivedDatagram rd = channel.receive(timeoutMs);

            if (rd == null) {
              
                if (stats != null) {
                    stats.timeouts++;
                    stats.retransmissions += (nextSeqNum - base);
                }
                if (rttEstimator != null) {
                    rttEstimator.onTimeout();
                }
                if (cc != null) {
                    cc.onTimeout();
                    reportCwnd(listener, cc, t0, mss, "TIMEOUT");
                }

               
                nextSeqNum = base;
                dupAckCount = 0;
            } else if (!rd.checksumValid()) {
               
                continue;
            } else {
                Packet ackPkt = rd.packet();
                if (ackPkt.hasFlag(Packet.FLAG_ACK)) {
                    int ackNum = ackPkt.getAckNum();

                    if (flowController != null) {
                        flowController.updateRwnd(ackPkt.getWindow());
                    }

                    int ackedIndex = (ackNum - firstDataSeqNum) / mss;

                    if (ackedIndex > base) {
                       
                        int newlyAckedCount = ackedIndex - base;
                        base = ackedIndex;
                        dupAckCount = 0;
                        lastAckSeq = ackNum;

                        if (rttEstimator != null) {
                            rttEstimator.recordSample(System.currentTimeMillis() - t0);
                        }

                        if (cc != null) {
                            for (int i = 0; i < newlyAckedCount; i++) {
                                cc.onNewAck();
                            }
                            reportCwnd(listener, cc, t0, mss, "NEW_ACK");
                        }
                    } else if (ackNum == lastAckSeq) {
                       
                        dupAckCount++;
                        if (cc != null) {
                            boolean fastRetransmit = cc.onDupAck();
                            if (fastRetransmit) {
                                if (stats != null) {
                                    stats.fastRtx++;
                                    stats.retransmissions++;
                                    stats.packetsSent++;
                                }
                                byte[] chunk = chunks.get(base);
                                int seqNum = firstDataSeqNum + (base * mss);
                                Packet retransmitPkt = new Packet(seqNum, 0, Packet.FLAG_DATA, 0, chunk);
                                channel.send(retransmitPkt, receiverHost, receiverPort, false);

                                reportCwnd(listener, cc, t0, mss, "3_DUP_ACK");
                            } else {
                                reportCwnd(listener, cc, t0, mss, "DUP_ACK");
                            }
                        }
                    }
                }
            }

           
            if (listener != null) {
                double elapsedSec = Math.max(0.001, (System.currentTimeMillis() - t0) / 1000.0);
                double sentKiB = (base * (double) mss) / 1024.0;
                listener.onThroughputSample(elapsedSec, sentKiB / elapsedSec);
            }
        }

        long totalElapsed = System.currentTimeMillis() - t0;
        if (stats != null) {
            stats.completionTimeSec = totalElapsed / 1000.0;
            if (stats.completionTimeSec > 0) {
                stats.throughputKiBs = (fileBytes.length / 1024.0) / stats.completionTimeSec;
                stats.goodputKiBs = stats.throughputKiBs;
            }
            if (rttEstimator != null) {
                stats.finalEstRttMs = rttEstimator.getEstRttMs();
                stats.finalRtoMs = (double)rttEstimator.getRtoMs();
            }
        }

        return firstDataSeqNum + (totalChunks * mss);
    }

    private void reportCwnd(MetricsListener listener, CongestionController cc, long t0, int mss, String tag) {
        if (listener != null && cc != null) {
            double elapsedSec = (System.currentTimeMillis() - t0) / 1000.0;
            int cwndBytes = (int) (cc.getCwnd() * mss);
            int ssthreshBytes = (int) (cc.getSsthresh() * mss);
            listener.onCwndChanged(elapsedSec, cwndBytes, ssthreshBytes, cc.getState(), tag);
        }
    }

    private List<byte[]> splitIntoChunks(byte[] data, int mss) {
        List<byte[]> chunks = new ArrayList<>();
        if (data == null || data.length == 0) {
            chunks.add(new byte[0]);
            return chunks;
        }

        int offset = 0;
        while (offset < data.length) {
            int length = Math.min(mss, data.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(data, offset, chunk, 0, length);
            chunks.add(chunk);
            offset += length;
        }
        return chunks;
    }
}
