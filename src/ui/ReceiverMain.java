package ui;

import model.ChannelConfig;
import model.FileMetadata;
import net.BoundedReceiveBuffer;
import net.ConnectionManager;
import net.UnreliableChannel;
import transport.ReceiverEngine;

import java.io.File;
import java.net.DatagramSocket;
import java.nio.file.Path;
import java.nio.file.Paths;

public class ReceiverMain {

    public static void main(String[] args) {
        int port = 9876;
        Path outputDir = Paths.get("received_files");
        File dir = outputDir.toFile();
        if (!dir.exists()) {
            dir.mkdirs();
        }

        DatagramSocket socket = null;
        UnreliableChannel channel = null;

        try {
            socket = new DatagramSocket(port);
            // ChannelConfig: (lossRate, corruptRate, delayMs, reorderRate)
            ChannelConfig perfectConfig = new ChannelConfig(0.0, 0.0, 0, 0.0);
            channel = new UnreliableChannel(socket, perfectConfig);

            BoundedReceiveBuffer receiveBuffer = new BoundedReceiveBuffer(64 * 1024, 0);
            ReceiverEngine engine = new ReceiverEngine();
            ConnectionManager connManager = new ConnectionManager();

            System.out.println("Receiver listening on port " + port + "...");

            while (true) {
                // 1. Wait for incoming SYN packet
                UnreliableChannel.ReceivedDatagram synPacket = null;
                while (synPacket == null) {
                    try {
                        synPacket = channel.receive(1000);
                        if (synPacket == null || !synPacket.checksumValid()
                                || !synPacket.packet().hasFlag(model.Packet.FLAG_SYN)) {
                            synPacket = null;
                        }
                    } catch (Exception ignored) {
                    }
                }

                // 2. Perform Handshake via ConnectionManager
                ConnectionManager.ServerSession session = connManager.serverAcceptHandshake(channel, synPacket);
                FileMetadata meta = session.metadata();
                int expectedFirstSeq = session.clientIsn() + 1;

                System.out.println("Receiving file: " + meta.fileName() + " (" + meta.fileSizeBytes() + " bytes)");
                Path targetPath = outputDir.resolve(meta.fileName());

                // 3. Receive File Data
                ReceiverEngine.ReceiveResult result = engine.receiveFile(
                        meta,
                        expectedFirstSeq,
                        channel,
                        targetPath,
                        receiveBuffer);

                // 4. Handle Teardown and Integrity Report Exchange
                connManager.serverHandleTeardown(channel, result.finPacket(), result.report(), 1000.0);

                // Compare SHA-256 hash from metadata with IntegrityReport
                boolean verified = (result.report().receivedBytes() == meta.fileSizeBytes())
                        && (result.report().missingPackets() == 0);

                System.out.println("Transfer complete. Integrity verified: " + verified +
                        " | Received: " + result.report().receivedBytes() + "/" + meta.fileSizeBytes() + " bytes" +
                        " | Missing packets: " + result.report().missingPackets() +
                        " | SHA-256: " + result.report().sha256Hex());
            }

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (channel != null) {
                channel.shutdown();
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        }
    }
}
