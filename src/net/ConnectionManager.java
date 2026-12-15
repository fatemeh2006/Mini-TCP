package net;

import model.FileMetadata;
import model.IntegrityReport;
import model.TransferMode;

import java.net.InetAddress;
import java.util.Random;


public class ConnectionManager {
    public static final int MAX_RETRIES = 5;
    private static final int DEFAULT_CTRL_WINDOW = 65535;

    private final Random random = new Random();

    private TransferMode lastMode = TransferMode.GBN;

    private int lastServerIsn = 0;

    private int lastConnectionTimeouts = 0;

    public record ServerSession(int clientIsn, FileMetadata metadata, InetAddress clientAddr, int clientPort) {}


    public int clientHandshake(UnreliableChannel channel, InetAddress host, int port,
                               FileMetadata metadata, int initialRtoMs) throws Exception {
        throw new UnsupportedOperationException("");
    }


    public IntegrityReport clientTeardown(UnreliableChannel channel, InetAddress host, int port,
                                          int nextSeqNum, double currentRtoMs) throws Exception {
        throw new UnsupportedOperationException("");
    }


    public ServerSession serverAcceptHandshake(UnreliableChannel channel,
                                               UnreliableChannel.ReceivedDatagram synPacket) throws Exception {
        throw new UnsupportedOperationException("");
    }


    public void serverHandleTeardown(UnreliableChannel channel,
                                     UnreliableChannel.ReceivedDatagram finPacket,
                                     IntegrityReport report,
                                     double currentRtoMs) throws Exception {
        throw new UnsupportedOperationException("");
    }
}