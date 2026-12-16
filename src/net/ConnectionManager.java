package net;

import model.FileMetadata;
import model.IntegrityReport;
import model.Packet;
import model.TransferMode;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Random;

import java.io.IOException;
import java.net.PortUnreachableException;
import java.net.SocketTimeoutException;
import java.util.function.Predicate;


public class ConnectionManager {
    public static final int MAX_RETRIES = 5;
    private static final int DEFAULT_CTRL_WINDOW = 65535;

    private final Random random = new Random();

    private TransferMode lastMode = TransferMode.GBN;

    private int lastServerIsn = 0;

    private int lastConnectionTimeouts = 0;
    private long lastTimeWaitMs = 0;

    public int getLastConnectionTimeouts() { return lastConnectionTimeouts; }
    public long getLastTimeWaitMs() { return lastTimeWaitMs; }

    public record ServerSession(int clientIsn, FileMetadata metadata, InetAddress clientAddr, int clientPort) {}


    public int clientHandshake(UnreliableChannel channel, InetAddress host, int port,
                               FileMetadata metadata, int initialRtoMs) throws Exception {
        this.lastMode = metadata.mode();
        this.lastConnectionTimeouts = 0;
        int timeoutMs = Math.max(100, initialRtoMs);

        int clientIsn = random.nextInt(100_000) + 1;
        Packet syn = new Packet(clientIsn, 0, Packet.FLAG_SYN, DEFAULT_CTRL_WINDOW, null);

        UnreliableChannel.ReceivedDatagram synAckDatagram = sendAndWaitFor(
                channel, syn, host, port, timeoutMs,
                p -> isSynAck(p) && p.getAckNum() == clientIsn + 1,
                "SYN"
        );
        int serverIsn = synAckDatagram.packet().getSeqNum();

        Packet ack3 = new Packet(clientIsn + 1, serverIsn + 1, Packet.FLAG_ACK, DEFAULT_CTRL_WINDOW, null);
        channel.send(ack3, host, port, false);

        if (metadata.mode() != TransferMode.RAW) {
            System.out.println("[CONN] SYN -> SYN-ACK -> ACK (ESTABLISHED)");
        }

        byte[] metaPayload = serializeMetadata(metadata);
        Packet metaPacket = new Packet(clientIsn + 1, serverIsn + 1, Packet.FLAG_META, DEFAULT_CTRL_WINDOW, metaPayload);

        sendAndWaitFor(
                channel, metaPacket, host, port, timeoutMs,
                this::isMetaAck,
                null
        );

        return clientIsn;
    }



    public ServerSession serverAcceptHandshake(UnreliableChannel channel,
                                               UnreliableChannel.ReceivedDatagram synPacket) throws Exception {
        InetAddress clientAddr = synPacket.senderAddr();
        int clientPort = synPacket.senderPort();
        int clientIsn = synPacket.packet().getSeqNum();
        int serverIsn = random.nextInt(100_000) + 1;
        this.lastServerIsn = serverIsn;

        Packet synAck = new Packet(serverIsn, clientIsn + 1,
                (byte) (Packet.FLAG_SYN | Packet.FLAG_ACK), DEFAULT_CTRL_WINDOW, null);

        int timeoutMs = 500;
        boolean ack3Received = false;
        Packet metaPacket = null;

        for (int attempt = 1; attempt <= MAX_RETRIES && !ack3Received; attempt++) {
            channel.send(synAck, clientAddr, clientPort, false);

            long deadline = System.currentTimeMillis() + timeoutMs;
            while (true) {
                int remaining = (int) (deadline - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                if (dg == null) break;

                Packet p = dg.packet();
                if (isPlainAck(p) && p.getAckNum() == serverIsn + 1) {
                    ack3Received = true;
                    break;
                } else if (isMetaRequest(p)) {
                    ack3Received = true;
                    metaPacket = p;
                    break;
                } else if (isPlainSyn(p) && p.getSeqNum() == clientIsn) {
                    channel.send(synAck, clientAddr, clientPort, false);
                }
            }
        }

        if (!ack3Received) {
            throw new IOException("CONNECTION_ERROR");
        }

        if (metaPacket == null) {
            for (int attempt = 1; attempt <= MAX_RETRIES && metaPacket == null; attempt++) {
                long deadline = System.currentTimeMillis() + timeoutMs;
                while (true) {
                    int remaining = (int) (deadline - System.currentTimeMillis());
                    if (remaining <= 0) break;

                    UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                    if (dg == null) break;

                    Packet p = dg.packet();
                    if (isMetaRequest(p)) {
                        metaPacket = p;
                        break;
                    } else if (isPlainSyn(p) && p.getSeqNum() == clientIsn) {
                        channel.send(synAck, clientAddr, clientPort, false);
                    }
                }
            }
        }

        if (metaPacket == null) {
            throw new IOException("CONNECTION_ERROR");
        }

        FileMetadata metadata = parseMetadata(metaPacket.getPayload());
        Packet metaAck = new Packet(serverIsn + 1, clientIsn + 1,
                (byte) (Packet.FLAG_META | Packet.FLAG_ACK), DEFAULT_CTRL_WINDOW, null);
        channel.send(metaAck, clientAddr, clientPort, false);

        return new ServerSession(clientIsn, metadata, clientAddr, clientPort);
    }


    public IntegrityReport clientTeardown(UnreliableChannel channel, InetAddress host, int port,
                                          int nextSeqNum, double currentRtoMs) throws Exception {
        int timeoutMs = Math.max(200, (int) Math.ceil(currentRtoMs));
        Packet fin = new Packet(nextSeqNum, 0, Packet.FLAG_FIN, DEFAULT_CTRL_WINDOW, null);

        boolean finAcked = false;
        IntegrityReport report = null;
        Integer serverFinSeq = null;

        for (int attempt = 1; attempt <= MAX_RETRIES && report == null; attempt++) {
            if (!finAcked) {
                channel.send(fin, host, port, false);
            }

            long deadline = System.currentTimeMillis() + timeoutMs;
            while (report == null) {
                int remaining = (int) (deadline - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                if (dg == null) break;

                Packet p = dg.packet();
                if (isPlainAck(p) && p.getAckNum() == nextSeqNum + 1) {
                    finAcked = true;
                } else if (isReport(p)) {
                    finAcked = true;
                    report = parseReport(p.getPayload());
                    Packet reportAck = new Packet(nextSeqNum + 1, p.getSeqNum() + 1,
                            (byte) (Packet.FLAG_REPORT | Packet.FLAG_ACK), DEFAULT_CTRL_WINDOW, null);
                    channel.send(reportAck, host, port, false);
                } else if (isPlainFin(p)) {
                    serverFinSeq = p.getSeqNum();
                }
            }
        }

        if (report == null) {
            throw new IOException("CONNECTION_ERROR");
        }

        Packet reportAckReuse = new Packet(nextSeqNum + 1, 0,
                (byte) (Packet.FLAG_REPORT | Packet.FLAG_ACK), DEFAULT_CTRL_WINDOW, null);

        for (int attempt = 1; attempt <= MAX_RETRIES && serverFinSeq == null; attempt++) {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (serverFinSeq == null) {
                int remaining = (int) (deadline - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                if (dg == null) break;

                Packet p = dg.packet();
                if (isPlainFin(p)) {
                    serverFinSeq = p.getSeqNum();
                } else if (isReport(p)) {
                    channel.send(reportAckReuse, host, port, false);
                }
            }
        }

        if (serverFinSeq == null) {
            throw new IOException("CONNECTION_ERROR");
        }

        Packet finalAck = new Packet(nextSeqNum + 1, serverFinSeq + 1, Packet.FLAG_ACK, DEFAULT_CTRL_WINDOW, null);
        channel.send(finalAck, host, port, false);

        long timeWaitStart = System.currentTimeMillis();
        long waitDurationMs = (lastMode == TransferMode.RAW)
                ? 0L
                : Math.max(50L, (long) Math.ceil(2.0 * currentRtoMs));

        if (waitDurationMs > 0) {
            long endTime = timeWaitStart + waitDurationMs;
            while (true) {
                int remaining = (int) (endTime - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                if (dg == null) break;

                Packet p = dg.packet();
                if (isPlainFin(p)) {
                    channel.send(finalAck, host, port, false);
                } else if (isReport(p)) {
                    channel.send(reportAckReuse, host, port, false);
                }
            }
        }
        this.lastTimeWaitMs = System.currentTimeMillis() - timeWaitStart;

        if (lastMode != TransferMode.RAW) {
            System.out.println("[CONN] FIN -> ACK -> FIN -> ACK (TIME_WAIT -> CLOSED)");
        }

        return report;
    }

    public void serverHandleTeardown(UnreliableChannel channel,
                                     UnreliableChannel.ReceivedDatagram finPacket,
                                     IntegrityReport report,
                                     double currentRtoMs) throws Exception {
        InetAddress clientAddr = finPacket.senderAddr();
        int clientPort = finPacket.senderPort();
        int clientFinSeq = finPacket.packet().getSeqNum();
        int serverFinSeq = this.lastServerIsn + 1;
        int timeoutMs = Math.max(200, (int) Math.ceil(currentRtoMs));

        Packet finAck = new Packet(serverFinSeq, clientFinSeq + 1, Packet.FLAG_ACK, DEFAULT_CTRL_WINDOW, null);
        channel.send(finAck, clientAddr, clientPort, false);

        Packet reportPacket = new Packet(serverFinSeq, clientFinSeq + 1,
                Packet.FLAG_REPORT, DEFAULT_CTRL_WINDOW, serializeReport(report));

        boolean reportAcked = false;
        for (int attempt = 1; attempt <= MAX_RETRIES && !reportAcked; attempt++) {
            channel.send(reportPacket, clientAddr, clientPort, false);

            long deadline = System.currentTimeMillis() + timeoutMs;
            while (!reportAcked) {
                int remaining = (int) (deadline - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                if (dg == null) break;

                Packet p = dg.packet();
                if (isReportAck(p)) {
                    reportAcked = true;
                } else if (isPlainFin(p)) {
                    channel.send(finAck, clientAddr, clientPort, false);
                }
            }
        }

        Packet serverFin = new Packet(serverFinSeq, clientFinSeq + 1, Packet.FLAG_FIN, DEFAULT_CTRL_WINDOW, null);

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            channel.send(serverFin, clientAddr, clientPort, false);

            long deadline = System.currentTimeMillis() + timeoutMs;
            while (true) {
                int remaining = (int) (deadline - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram dg = receiveValidOrNull(channel, remaining);
                if (dg == null) break;

                Packet p = dg.packet();
                if (isPlainAck(p) && p.getAckNum() == serverFinSeq + 1) {
                    return;
                } else if (isPlainFin(p)) {
                    channel.send(finAck, clientAddr, clientPort, false);
                }
            }
        }
    }

    private byte[] serializeMetadata(FileMetadata meta) {
        String baseName = Path.of(meta.fileName()).getFileName().toString();
        String text = baseName + "|" + meta.fileSizeBytes() + "|" + meta.mode().name() + "|" + meta.returnDelayMs();
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private FileMetadata parseMetadata(byte[] payload) {
        String text = new String(payload, StandardCharsets.UTF_8);
        String[] parts = text.split("\\|", 4);
        return new FileMetadata(
                parts[0],
                Long.parseLong(parts[1]),
                TransferMode.fromString(parts[2]),
                Integer.parseInt(parts[3])
        );
    }

    private byte[] serializeReport(IntegrityReport report) {
        String text = report.receivedBytes() + "|" + report.missingPackets() + "|" + report.sha256Hex();
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private IntegrityReport parseReport(byte[] payload) {
        String text = new String(payload, StandardCharsets.UTF_8);
        String[] parts = text.split("\\|", 3);
        return new IntegrityReport(
                Long.parseLong(parts[0]),
                Integer.parseInt(parts[1]),
                parts[2]
        );
    }


    private boolean isPlainSyn(Packet p) {
        return p.hasFlag(Packet.FLAG_SYN) && !p.hasFlag(Packet.FLAG_ACK);
    }

    private boolean isSynAck(Packet p) {
        return p.hasFlag(Packet.FLAG_SYN) && p.hasFlag(Packet.FLAG_ACK);
    }

    private boolean isPlainAck(Packet p) {
        return p.hasFlag(Packet.FLAG_ACK)
                && !p.hasFlag(Packet.FLAG_SYN)
                && !p.hasFlag(Packet.FLAG_FIN)
                && !p.hasFlag(Packet.FLAG_META)
                && !p.hasFlag(Packet.FLAG_REPORT);
    }

    private boolean isPlainFin(Packet p) {
        return p.hasFlag(Packet.FLAG_FIN) && !p.hasFlag(Packet.FLAG_ACK);
    }

    private boolean isMetaRequest(Packet p) {
        return p.hasFlag(Packet.FLAG_META) && !p.hasFlag(Packet.FLAG_ACK);
    }

    private boolean isMetaAck(Packet p) {
        return p.hasFlag(Packet.FLAG_META) && p.hasFlag(Packet.FLAG_ACK);
    }

    private boolean isReport(Packet p) {
        return p.hasFlag(Packet.FLAG_REPORT) && !p.hasFlag(Packet.FLAG_ACK);
    }

    private boolean isReportAck(Packet p) {
        return p.hasFlag(Packet.FLAG_REPORT) && p.hasFlag(Packet.FLAG_ACK);
    }


    private UnreliableChannel.ReceivedDatagram receiveValidOrNull(UnreliableChannel channel, int timeoutMs)
            throws IOException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            int remaining = (int) (deadline - System.currentTimeMillis());
            if (remaining <= 0) return null;

            try {
                UnreliableChannel.ReceivedDatagram dg = channel.receive(remaining);
                if (dg == null || !dg.checksumValid()) {
                    continue;
                }
                return dg;
            } catch (SocketTimeoutException e) {
                return null;
            } catch (PortUnreachableException e) {
                try {
                    Thread.sleep(Math.max(1, remaining));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }
        }
    }


    private UnreliableChannel.ReceivedDatagram sendAndWaitFor(
            UnreliableChannel channel, Packet toSend, InetAddress host, int port,
            int timeoutMs, Predicate<Packet> expectedResponse, String logLabel) throws Exception {

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            channel.send(toSend, host, port, false);

            long deadline = System.currentTimeMillis() + timeoutMs;
            while (true) {
                int remaining = (int) (deadline - System.currentTimeMillis());
                if (remaining <= 0) break;

                UnreliableChannel.ReceivedDatagram received = receiveValidOrNull(channel, remaining);
                if (received == null) break;

                if (expectedResponse.test(received.packet())) {
                    return received;
                }
            }

            if (logLabel != null) {
                this.lastConnectionTimeouts++;
                System.out.printf("[CONN] Sending %s (attempt %d/%d)... TIMEOUT%s%n",
                        logLabel, attempt, MAX_RETRIES, (attempt == MAX_RETRIES ? " -> Aborted." : ""));
            }
        }
        throw new IOException("CONNECTION_ERROR");
    }

}