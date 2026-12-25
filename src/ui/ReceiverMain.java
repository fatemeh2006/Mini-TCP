package ui;

import model.ChannelConfig;
import model.FileMetadata;
import model.TransferMode;
import net.BoundedReceiveBuffer;
import net.ConnectionManager;
import net.UnreliableChannel;
import transport.ReceiverEngine;

import java.net.DatagramSocket;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

public class ReceiverMain {
    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        int port = 9000;
        // Optional B1 demo settings (JVM properties), e.g. java -Drwnd=4096 -DreadDelay=20 ui.ReceiverMain
        int rwndBytes = Math.max(model.Packet.DEFAULT_MSS, Integer.getInteger("rwnd", 64 * 1024));
        int readDelayMs = Math.max(0, Integer.getInteger("readDelay", 0));
        ChannelConfig perfectConfig = new ChannelConfig(0.0, 0.0, 0, 0.0);
        try (DatagramSocket socket = new DatagramSocket(port)) {
            UnreliableChannel channel = new UnreliableChannel(socket, perfectConfig);
            ReceiverEngine engine = new ReceiverEngine();
            ConnectionManager connManager = new ConnectionManager();

            System.out.println("Mini-TCP Receiver ready on port " + port + ".");

            while (true) {
                try {
                    channel.updateConfig(perfectConfig);
                    channel.setSeqBase(0);

                    UnreliableChannel.ReceivedDatagram syn = channel.receive(0);
                    if (!syn.checksumValid() || syn.packet().getFlags() != model.Packet.FLAG_SYN) {
                        continue;
                    }

                    ConnectionManager.ServerSession session = connManager.serverAcceptHandshake(channel, syn);
                    FileMetadata meta = session.metadata();
                    Path target = Paths.get("recv_" + Paths.get(meta.fileName()).getFileName());

                    ReceiverEngine.ReceiveResult result = engine.receiveFile(
                            meta, session.clientIsn() + 1, channel, target,
                            new BoundedReceiveBuffer(rwndBytes, readDelayMs), connManager.getLastMetaAck());

                    double rto = Math.max(1000, 4.0 * meta.returnDelayMs() + 200);
                    connManager.serverHandleTeardown(channel, result.finPacket(), result.report(), rto);

                    String missing = meta.mode() == TransferMode.RAW && result.report().missingPackets() > 0
                            ? " - missing " + result.report().missingPackets() + " packets" : "";
                    System.out.println("Saved " + target + " (" + result.report().receivedBytes()
                            + " bytes" + missing + ").");
                } catch (Exception e) {
                    System.out.println("Transfer aborted: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            System.out.println("Receiver error: " + e.getMessage());
        }
    }
}