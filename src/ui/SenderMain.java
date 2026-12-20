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
    private TransferMode mode = TransferMode.STOP_AND_WAIT;
    private CongestionController congestionCtrl = new TcpRenoController(16.0);
    private LiveDashboard activeDashboard = null;

    // ثبت تاریخچه برای رسم نمودار (M6 / B3)
    private final List<CwndPlotter.DataPoint> cwndHistory = Collections.synchronizedList(new ArrayList<>());

    public SenderMain(String host, int port) {
        this.targetHost = host;
        this.targetPort = port;
    }

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 9000;
        SenderMain sender = new SenderMain(host, port);
        sender.startInteractiveLoop();
    }

    public void startInteractiveLoop() {
        Scanner scanner = new Scanner(System.in);
        System.out.println("Sender started. Target: " + targetHost + ":" + targetPort);
        printHelp();

        while (true) {
            System.out.print("> ");
            if (!scanner.hasNextLine()) break;
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;

            String[] parts = line.split("\\s+");
            String cmd = parts[0].toLowerCase();

            switch (cmd) {
                case "quit":
                case "exit":
                    return;

                case "help":
                    printHelp();
                    break;

                case "dashboard":
                    if (activeDashboard == null) {
                        activeDashboard = new LiveDashboard();
                    }
                    activeDashboard.display();
                    System.out.println("LiveDashboard opened.");
                    break;

                case "plot":
                    try {
                        Path outPath = Paths.get("cwnd_plot.png");
                        CwndPlotter.saveCwndChart(new ArrayList<>(cwndHistory), outPath);
                        System.out.println("Plot saved successfully to: " + outPath.toAbsolutePath());
                    } catch (Exception e) {
                        System.err.println("Failed to save plot: " + e.getMessage());
                    }
                    break;

                case "compare_cc":
                    handleCompareCc(parts);
                    break;

                case "mode":
                    if (parts.length > 1) {
                        setMode(parts[1]);
                    } else {
                        System.out.println("Current mode: " + mode);
                    }
                    break;

                case "cwnd":
                    if (parts.length > 1) {
                        if (parts[1].equalsIgnoreCase("TAHOE")) {
                            congestionCtrl = new TcpTahoeController(16.0);
                        } else {
                            congestionCtrl = new TcpRenoController(16.0);
                        }
                        System.out.println("Congestion control set to: " + congestionCtrl.getClass().getSimpleName());
                    } else {
                        System.out.println("Current CC: " + congestionCtrl.getClass().getSimpleName());
                    }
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
        System.out.println("================ Commands ================");
        System.out.println("  send <file> [mode] [loss] [corrupt] [delay_ms] [reorder]");
        System.out.println("  mode <RAW|SAW|GBN|SR>");
        System.out.println("  cwnd <RENO|TAHOE>");
        System.out.println("  plot                       (Saves cwnd_plot.png)");
        System.out.println("  compare_cc <file>          (Compares Reno vs Tahoe, saves tahoe_vs_reno.png)");
        System.out.println("  dashboard                  (Opens live Swing dashboard)");
        System.out.println("  sha <file>                 (Computes SHA-256)");
        System.out.println("  help / exit");
        System.out.println("==========================================");
    }

    private void setMode(String m) {
        String up = m.toUpperCase();
        if (up.equals("SAW") || up.equals("STOP_AND_WAIT")) {
            mode = TransferMode.STOP_AND_WAIT;
        } else if (up.equals("GBN")) {
            mode = TransferMode.GBN;
        } else if (up.equals("SR")) {
            mode = TransferMode.SR;
        } else if (up.equals("RAW")) {
            mode = TransferMode.RAW;
        } else {
            System.out.println("Unknown mode: " + m);
            return;
        }
        System.out.println("Mode set to: " + mode);
    }

    private void handleSend(String[] parts) {
        if (parts.length < 2) {
            System.out.println("Usage: send <file> [<mode> <loss> <corrupt> <delay_ms> <reorder>]");
            return;
        }

        File file = new File(parts[1]);
        if (!file.exists()) {
            System.out.println("File not found: " + parts[1]);
            TransferStats errStats = new TransferStats();
            errStats.mode = this.mode;
            errStats.status = TransferStats.Status.INVALID_INPUT;
            errStats.fileName = parts[1];
            printResultBlock(errStats);
            return;
        }

        TransferMode activeMode = this.mode;
        double loss = 0.0;
        double corrupt = 0.0;
        int delay = 0;
        double reorder = 0.0;

        if (parts.length >= 7) {
            String mStr = parts[2].toUpperCase();
            if (mStr.equals("SAW")) activeMode = TransferMode.STOP_AND_WAIT;
            else if (mStr.equals("GBN")) activeMode = TransferMode.GBN;
            else if (mStr.equals("SR")) activeMode = TransferMode.SR;
            else if (mStr.equals("RAW")) activeMode = TransferMode.RAW;

            loss = Double.parseDouble(parts[3]);
            corrupt = Double.parseDouble(parts[4]);
            delay = Integer.parseInt(parts[5]);
            reorder = Double.parseDouble(parts[6]);
        } else if (parts.length > 2) {
            setMode(parts[2]);
            activeMode = this.mode;
        }

        ChannelConfig channelConfig = new ChannelConfig(loss, corrupt, delay, reorder);
        cwndHistory.clear();
        TransferStats stats = executeTransfer(file, activeMode, channelConfig, this.congestionCtrl);
        printResultBlock(stats);
    }

    private void handleCompareCc(String[] parts) {
        if (parts.length < 2) {
            System.out.println("Usage: compare_cc <file>");
            return;
        }
        File file = new File(parts[1]);
        if (!file.exists()) {
            System.out.println("File not found: " + parts[1]);
            return;
        }

        System.out.println(">>> Running test with TCP Reno...");
        cwndHistory.clear();
        ChannelConfig config = new ChannelConfig(0.05, 0.0, 10, 0.0); // اندکی افت پکت برای مشاهده رفتار پنجره
        executeTransfer(file, TransferMode.GBN, config, new TcpRenoController(16.0));
        List<CwndPlotter.DataPoint> renoData = new ArrayList<>(cwndHistory);

        System.out.println(">>> Running test with TCP Tahoe...");
        cwndHistory.clear();
        executeTransfer(file, TransferMode.GBN, config, new TcpTahoeController(16.0));
        List<CwndPlotter.DataPoint> tahoeData = new ArrayList<>(cwndHistory);

        try {
            Path out = Paths.get("tahoe_vs_reno.png");
            CwndPlotter.saveComparisonChart(renoData, tahoeData, out);
            System.out.println("Comparison plot saved to: " + out.toAbsolutePath());
        } catch (Exception e) {
            System.err.println("Failed to save comparison plot: " + e.getMessage());
        }
    }

    private TransferStats executeTransfer(File file, TransferMode activeMode,
                                          ChannelConfig config, CongestionController cc) {
        TransferStats stats = new TransferStats();
        stats.mode = activeMode;
        stats.fileName = file.getName();
        stats.fileSizeBytes = file.length();

        DatagramSocket socket = null;
        long startTime = System.currentTimeMillis();

        try {
            socket = new DatagramSocket();
            UnreliableChannel channel = new UnreliableChannel(socket, config);
            InetAddress receiverAddr = InetAddress.getByName(targetHost);

            FlowController flowCtrl = FlowController.unlimited();
            RttEstimator rttEstimator = new RttEstimator();
            ConnectionManager connMgr = new ConnectionManager();

            TransferStrategy strategy;
            if (activeMode == TransferMode.GBN) {
                strategy = new GbnSender();
            } else if (activeMode == TransferMode.SR) {
                strategy = new SelectiveRepeatSender();
            } else if (activeMode == TransferMode.RAW) {
                strategy = new RawSender();
            } else {
                strategy = new StopAndWaitSender();
            }

            FileMetadata metadata = new FileMetadata(file.getName(), file.length(), activeMode, 0);

            // Handshake (Timeout: 3000ms)
            int initialSeq = connMgr.clientHandshake(channel, receiverAddr, targetPort, metadata, 3000);

            // Data transfer
            int nextSeq = strategy.sendFile(
                    file.toPath(), initialSeq + 1, channel, receiverAddr, targetPort,
                    rttEstimator,
                    (activeMode == TransferMode.GBN || activeMode == TransferMode.SR) ? cc : null,
                    flowCtrl, stats, this);

            // Teardown
            double rtt = rttEstimator.getEstRttMs() > 0 ? rttEstimator.getEstRttMs() : 500.0;
            IntegrityReport report = connMgr.clientTeardown(channel, receiverAddr, targetPort, nextSeq, rtt);

            long durationMs = Math.max(1, System.currentTimeMillis() - startTime);
            stats.completionTimeSec = durationMs / 1000.0;
            stats.throughputKiBs = (stats.fileSizeBytes / 1024.0) / stats.completionTimeSec;
            stats.goodputKiBs = stats.throughputKiBs; // Based on payload delivered

            if (rttEstimator.getEstRttMs() > 0) {
                stats.finalEstRttMs = rttEstimator.getEstRttMs();
                stats.finalRtoMs =(double) rttEstimator.getRtoMs();
            }

            if (report != null) {
                String localSha = calculateSha256(file.toPath());
                if (localSha.equalsIgnoreCase(report.sha256Hex())) {
                    stats.integrity = TransferStats.Integrity.MATCH;
                } else {
                    stats.integrity = TransferStats.Integrity.MISMATCH;
                }
            } else {
                stats.integrity = TransferStats.Integrity.NONE;
            }
            stats.status = TransferStats.Status.OK;

        } catch (Exception e) {
            stats.status = TransferStats.Status.CONNECTION_ERROR;
            long durationMs = Math.max(1, System.currentTimeMillis() - startTime);
            stats.completionTimeSec = durationMs / 1000.0;
        } finally {
            if (socket != null && !socket.isClosed()) socket.close();
        }

        return stats;
    }

    private void printResultBlock(TransferStats stats) {
        System.out.println("==================== TRANSFER RESULT ====================");
        System.out.printf("Mode:            %s%n", stats.mode != null ? stats.mode : "-");
        System.out.printf("Status:          %s%n", stats.status);
        System.out.printf("File:            %s (%d bytes)%n", stats.fileName, stats.fileSizeBytes);
        System.out.printf("Packets Sent:    %d (Retransmissions: %d, FastRtx: %d, Timeouts: %d)%n",
                stats.packetsSent, stats.retransmissions, stats.fastRtx, stats.timeouts);
        System.out.printf("Completion Time: %.2f s%n", stats.completionTimeSec);
        System.out.printf("Throughput:      %.2f KiB/s%n", stats.throughputKiBs);
        System.out.printf("Goodput:         %.2f KiB/s%n", stats.goodputKiBs);
        System.out.printf("EstRTT / RTO:    %s / %s%n",
                stats.finalEstRttMs != null ? String.format("%.1f ms", stats.finalEstRttMs) : "-",
                stats.finalRtoMs != null ? String.format("%.1f ms", stats.finalRtoMs) : "-");
        System.out.printf("Integrity:       %s%n", stats.integrity);
        System.out.println("=========================================================");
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

    // --- MetricsListener Callbacks ---
    @Override
    public void onCwndChanged(double elapsedSec, double cwndBytes, double ssthreshBytes,
                              CongestionController.State state, String eventTag) {
        double cwndMss = cwndBytes / Packet.DEFAULT_MSS;
        double ssthreshMss = ssthreshBytes / Packet.DEFAULT_MSS;
        cwndHistory.add(new CwndPlotter.DataPoint(elapsedSec, cwndMss, ssthreshMss, eventTag));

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
