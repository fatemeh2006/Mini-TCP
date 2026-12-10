package net;

import model.ChannelConfig;
import model.Packet;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;

/** مالک: [نفر ۱] | فاز ۱ (M2) */
public class UnreliableChannel {
    public record ReceivedDatagram(Packet packet, InetAddress senderAddr, int senderPort, boolean checksumValid) {}

    private final DatagramSocket socket;
    private ChannelConfig config;

    public UnreliableChannel(DatagramSocket socket, ChannelConfig config) {
        this.socket = socket;
        this.config = config;
    }

    public void updateConfig(ChannelConfig config) { this.config = config; }
    public ChannelConfig getConfig() { return config; }

    /**
     * TODO [نفر ۱]: ارسال بسته روی UDP با اعمال Loss، Corrupt، Delay و Reorder.
     * - اگر applyDataFaults == true: خطاهای Loss/Corrupt/Reorder و Delay اعمال شوند.
     * - اگر applyDataFaults == false (پیام کنترلی): فقط Delay اعمال شود.
     * - Delay و Reorder باید با ScheduledExecutorService غیرمسدودکننده پیاده‌سازی شوند.
     */
    public void send(Packet packet, InetAddress targetAddr, int targetPort, boolean applyDataFaults)
            throws IOException {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }

    /** TODO [نفر ۱]: دریافت بسته با تایم‌اوت مشخص و پر کردن فیلد checksumValid */
    public ReceivedDatagram receive(int timeoutMs) throws SocketTimeoutException, IOException {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }

    /** TODO [نفر ۱]: تخلیه تمام بسته‌های منتظر در صف Delay/Reorder پیش از ارسال FIN */
    public void flushPending() {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }

    /** TODO [نفر ۱]: بستن تمیز ExecutorService در پایان برنامه */
    public void shutdown() {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }
}