package ui;

import congestion.CongestionController;
import congestion.TcpRenoController;
import congestion.TcpTahoeController;
import model.*;
import net.*;
import transport.*;

import java.io.File;
import java.io.InputStream;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.*;

public class SenderMain implements MetricsListener {

    private final String targetHost;
    private final int targetPort;
    private boolean tahoe = false;
    private LiveDashboard activeDashboard = null;

    final List<CwndPlotter.DataPoint> cwndHistory = Collections.synchronizedList(new ArrayList<>());
    public SenderMain(String host, int port) {
        this.targetHost = host;
        this.targetPort = port;
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 9000;
        SenderMain sender = new SenderMain(host, port);
        sender.startInteractiveLoop();
    }

    public void startInteractiveLoop() {
        Scanner scanner = new Scanner(System.in);
        System.out.println("Mini-TCP Sender ready.");

        while (true) {
            System.out.print("Enter command: ");
            if (!scanner.hasNextLine()) break;
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;

            String[] parts = line.split("\\s+");
            String cmd = parts[0].toLowerCase();

            switch (cmd) {
                case "quit":
                case "exit":
                    System.out.println("Bye.");
                    System.exit(0);
                    return;

                case "help":
                    printHelp();
                    break;

                case "dashboard":
                    if (activeDashboard == null) {
                        activeDashboard = new LiveDashboard();
                    }
                    activeDashboard.display();
                    System.out.println("Real-time dashboard enabled.");
                    break;

                case "plot":
                    try {
                        Path outPath = Paths.get("cwnd_plot.png");
                        CwndPlotter.saveCwndChart(new ArrayList<>(cwndHistory), outPath);
                        System.out.println("Congestion control chart saved to " + outPath);
                    } catch (Exception e) {
                        System.err.println("Failed to save plot: " + e.getMessage());
                    }
                    break;

                case "compare_cc":
                    handleCompareCc(parts);
                    break;

                case "cwnd":
                    if (parts.length > 1) tahoe = parts[1].equalsIgnoreCase("TAHOE");
                    System.out.println("Congestion control: " + (tahoe ? "Tahoe" : "Reno"));
                    break;

                case "sha":
                    if (parts.length > 1) {
                        File file = new File(parts[1]);
                        if (file.exists()) {
                            try {
                                System.out.println("SHA-256: " + calculateSha256(file.toPath()));
                            } catch (Exception e) {
                                System.out.println("Error computing SHA-256: " + e.getMessage());
                            }
                        } else {
                            System.out.println("File not found: " + parts[1]);
                        }
                    } else {
                        System.out.println("Usage: sha <file>");
                    }
                    break;

                case "send":
                    handleSend(parts);
                    break;

                default:
                    System.out.println("Unknown command: " + cmd + ". Type 'help' for available commands.");
            }
        }
    }

    private void printHelp() {
        System.out.println("  send <file> <raw|stop_and_wait|gbn|sr> <loss> <corrupt> <delay_ms> <reorder>");
        System.out.println("  plot                                (saves cwnd_plot.png)");
        System.out.println("  compare_cc <file> <loss> <delay_ms> (saves tahoe_vs_reno.png)");
        System.out.println("  cwnd <RENO|TAHOE> | dashboard on | sha <file> | help | exit");
    }

    private static TransferMode parseMode(String m) {
        return m.equalsIgnoreCase("saw") ? TransferMode.STOP_AND_WAIT : TransferMode.fromString(m);
    }

    private static double parseProbability(String s) {
        double v = Double.parseDouble(s);
        if (!(v >= 0.0 && v <= 1.0)) throw new IllegalArgumentException(s);
        return v;
    }

    private static boolean readable(File f) {
        return f.isFile() && f.canRead();
    }

    void handleSend(String[] parts) {
        TransferMode activeMode;
        ChannelConfig config;
        File file;
        try {
            if (parts.length != 7) throw new IllegalArgumentException("argument count");
            file = new File(parts[1]);
            activeMode = parseMode(parts[2]);
            config = new ChannelConfig(parseProbability(parts[3]), parseProbability(parts[4]),
                    Integer.parseInt(parts[5]), parseProbability(parts[6]));
            if (config.delayMs() < 0 || !readable(file)) throw new IllegalArgumentException("delay/file");
        } catch (IllegalArgumentException e) {
            printInvalid(parts.length > 1 ? parts[1] : "-");
            return;
        }
        cwndHistory.clear();
        CongestionController cc = tahoe ? new TcpTahoeController(16.0) : new TcpRenoController(16.0);
        printResultBlock(executeTransfer(file, activeMode, config, cc, new Random()));
    }

    void handleCompareCc(String[] parts) {
        File file;
        ChannelConfig config;
        try {
            if (parts.length != 4) throw new IllegalArgumentException();
            file = new File(parts[1]);
            config = new ChannelConfig(parseProbability(parts[2]), 0.0, Integer.parseInt(parts[3]), 0.0);
            if (config.delayMs() < 0 || !readable(file)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            System.out.println("Status          : INVALID_INPUT (usage: compare_cc <file> <loss> <delay_ms>)");
            return;
        }

        long seed = System.nanoTime();
        cwndHistory.clear();
        TransferStats reno = executeTransfer(file, TransferMode.GBN, config, new TcpRenoController(16.0), new Random(seed));
        List<CwndPlotter.DataPoint> renoData = new ArrayList<>(cwndHistory);
        cwndHistory.clear();
        TransferStats tahoeStats = executeTransfer(file, TransferMode.GBN, config, new TcpTahoeController(16.0), new Random(seed));
        List<CwndPlotter.DataPoint> tahoeData = new ArrayList<>(cwndHistory);

        for (Object[] r : new Object[][]{{"Reno ", reno}, {"Tahoe", tahoeStats}}) {
            TransferStats s = (TransferStats) r[1];
            System.out.printf("%s -> Completion Time: %.2f s | Goodput: %.2f KiB/s%n",
                    r[0], s.completionTimeSec, s.goodputKiBs);
        }
        try {
            Path out = Paths.get("tahoe_vs_reno.png");
            CwndPlotter.saveComparisonChart(renoData, tahoeData, out);
            System.out.println("Comparison chart saved to " + out);
        } catch (Exception e) {
            System.out.println("Failed to save comparison plot: " + e.getMessage());
        }
    }

    private TransferStats executeTransfer(File file, TransferMode activeMode, ChannelConfig config,
                                          CongestionController cc, Random random) {
        TransferStats stats = new TransferStats();
        stats.mode = activeMode;
        stats.fileName = file.getName();
        stats.fileSizeBytes = file.length();

        long startNs = System.nanoTime();
        UnreliableChannel channel = null;
        ConnectionManager connMgr = new ConnectionManager();

        try (DatagramSocket socket = new DatagramSocket()) {
            try {
                channel = new UnreliableChannel(socket, config, random);
                InetAddress receiverAddr = InetAddress.getByName(targetHost);
                RttEstimator rtt = new RttEstimator();

                TransferStrategy strategy = switch (activeMode) {
                    case GBN -> new GbnSender();
                    case SR -> new SelectiveRepeatSender();
                    case RAW -> new RawSender();
                    default -> new StopAndWaitSender();
                };

                int delay = config.delayMs();
                FileMetadata metadata = new FileMetadata(file.getName(), file.length(), activeMode, delay);
                int ctrlTimeout = Math.max(500, 4 * delay + 200);
                int isn = connMgr.clientHandshake(channel, receiverAddr, targetPort, metadata, ctrlTimeout);
                channel.setSeqBase(isn);

                int nextSeq = strategy.sendFile(file.toPath(), isn + 1, channel, receiverAddr, targetPort, rtt,
                        (activeMode == TransferMode.GBN || activeMode == TransferMode.SR) ? cc : null,
                        FlowController.createDynamic(65535), stats, this);
                channel.flushPending();

                double rto = Math.max(rtt.getRtoMs(), 4.0 * delay + 100);
                IntegrityReport report = connMgr.clientTeardown(channel, receiverAddr, targetPort, nextSeq,
                        rtt.hasSample() ? rto : 500);
                channel.flushPending();

                long from = channel.getFirstDataNanos() != 0 ? channel.getFirstDataNanos() : startNs;
                stats.completionTimeSec = Math.max(1e-6, (connMgr.getReportReceivedNanos() - from) / 1e9);
                stats.throughputKiBs = channel.getDataBytes() / 1024.0 / stats.completionTimeSec;
                stats.goodputKiBs = report.receivedBytes() / 1024.0 / stats.completionTimeSec;

                boolean measured = activeMode != TransferMode.RAW && rtt.hasSample();
                stats.finalEstRttMs = measured ? rtt.getEstRttMs() : null;
                stats.finalRtoMs = measured ? (double) rtt.getRtoMs() : null;

                stats.integrity = calculateSha256(file.toPath()).equalsIgnoreCase(report.sha256Hex())
                        ? TransferStats.Integrity.MATCH : TransferStats.Integrity.MISMATCH;
                stats.status = TransferStats.Status.OK;
            } catch (Exception e) {
                stats.status = TransferStats.Status.CONNECTION_ERROR;
                stats.completionTimeSec = (System.nanoTime() - startNs) / 1e9;
                stats.timeouts += connMgr.getLastConnectionTimeouts();
                stats.finalEstRttMs = null;
                stats.finalRtoMs = null;
            } finally {
                if (channel != null) {
                    stats.packetsSent = channel.getDataAttempts();
                    channel.shutdown();
                }
            }
        } catch (Exception e) {
            stats.status = TransferStats.Status.CONNECTION_ERROR;
        }
        return stats;
    }

    private void printInvalid(String name) {
        System.out.println("Mode            : -");
        System.out.println("Status          : INVALID_INPUT");
        System.out.println("File            : " + name);
        System.out.println("Packets Sent    : -");
        System.out.println("Completion Time : -");
        System.out.println("Throughput      : - | Goodput: -");
        System.out.println("Final EstRTT    : - | Final RTO: -");
        System.out.println("Integrity       : -");
    }

    private void printResultBlock(TransferStats s) {
        boolean ok = s.status == TransferStats.Status.OK;
        System.out.println("Mode            : " + s.mode.name().toLowerCase());
        System.out.println("Status          : " + s.status);
        System.out.printf("File            : %s (%d bytes)%n", s.fileName, s.fileSizeBytes);
        System.out.printf("Packets Sent    : %d (Retransmissions: %d, FastRtx: %d, Timeouts: %d)%n",
                s.packetsSent, s.retransmissions, s.fastRtx, s.timeouts);
        System.out.printf("Completion Time : %.2f s%n", s.completionTimeSec);
        System.out.println("Throughput      : " + (ok ? String.format("%.2f KiB/s", s.throughputKiBs) : "-")
                + " | Goodput: " + (ok ? String.format("%.2f KiB/s", s.goodputKiBs) : "-"));
        System.out.println("Final EstRTT    : " + ms(s.finalEstRttMs) + " | Final RTO: " + ms(s.finalRtoMs));
        System.out.println("Integrity       : " + (ok ? s.integrity.name() : "-"));
    }

    private static String ms(Double v) {
        return v == null ? "-" : String.format("%.1f ms", v);
    }

    private static String calculateSha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream is = Files.newInputStream(path)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = is.read(buf)) != -1) digest.update(buf, 0, r);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    @Override
    public void onCwndChanged(double elapsedSec, double cwndBytes, double ssthreshBytes,
                              CongestionController.State state, String eventTag) {
        double cwndMss = cwndBytes / Packet.DEFAULT_MSS;
        double ssthreshMss = ssthreshBytes / Packet.DEFAULT_MSS;
        cwndHistory.add(new CwndPlotter.DataPoint(elapsedSec, cwndMss, ssthreshMss, eventTag));

        net.Tap.emit(new net.Tap.Ev(false, 0, 0, 0, 0, 0, cwndMss, ssthreshMss, null));

        if (activeDashboard != null) {
            activeDashboard.onCwndChanged(0, cwndMss, ssthreshMss, state, eventTag);
        }
    }

    @Override
    public void onPacketSent(int seqNum, int sizeBytes) {
        if (activeDashboard != null) activeDashboard.onPacketSent(seqNum, sizeBytes);
    }

    @Override
    public void onPacketAcked(int ackNum) {
        if (activeDashboard != null) activeDashboard.onPacketAcked(ackNum);
    }

    @Override
    public void onPacketLoss(int seqNum, String reason) {
        if (activeDashboard != null) activeDashboard.onPacketLoss(seqNum, reason);
    }

    @Override
    public void onRttSample(double sampleRttMs, double estRttMs, double rtoMs) {
        if (activeDashboard != null) activeDashboard.onRttSample(sampleRttMs, estRttMs, rtoMs);
    }

    @Override
    public void onThroughputSample(double timeSec, double throughputBps) {
        if (activeDashboard != null) activeDashboard.onThroughputSample(timeSec, throughputBps);
    }
}