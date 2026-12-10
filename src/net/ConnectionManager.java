package net;

import model.FileMetadata;
import model.IntegrityReport;

import java.net.InetAddress;

/** مالک: [نفر ۳] | فاز ۱ (M3 - تست‌های T2, T9) */
public class ConnectionManager {
    public static final int MAX_RETRIES = 5;

    public record ServerSession(int clientIsn, FileMetadata metadata, InetAddress clientAddr, int clientPort) {}

    /**
     * TODO [نفر ۳]: 3-Way Handshake سمت Sender (SYN -> SYN-ACK -> ACK) + ارسال و تایید FileMetadata.
     * خروجی: ISN انتخاب‌شده (قطعه اول داده با ISN + 1 ارسال می‌شود).
     * در صورت شکست پس از MAX_RETRIES تلاش، IOException با پیام CONNECTION_ERROR پرتاب شود.
     */
    public int clientHandshake(UnreliableChannel channel, InetAddress host, int port,
                               FileMetadata metadata, int initialRtoMs) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /**
     * TODO [نفر ۳]: Teardown سمت Sender (FIN -> ACK -> FIN -> ACK)، دریافت IntegrityReport،
     * و ماندن در وضعیت TIME_WAIT به مدت 2 * currentRtoMs (پاسخ به FIN تکراری با ACK).
     */
    public IntegrityReport clientTeardown(UnreliableChannel channel, InetAddress host, int port,
                                          int nextSeqNum, double currentRtoMs) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /** TODO [نفر ۳]: پذیرش اتصال سمت Receiver (دریافت SYN، ارسال SYN-ACK، دریافت ACK و FileMetadata) */
    public ServerSession serverAcceptHandshake(UnreliableChannel channel,
                                               UnreliableChannel.ReceivedDatagram synPacket) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }

    /** TODO [نفر ۳]: تکمیل Teardown سمت Receiver پس از تحویل گرفتن finPacket و report از ReceiverEngine */
    public void serverHandleTeardown(UnreliableChannel channel,
                                     UnreliableChannel.ReceivedDatagram finPacket,
                                     IntegrityReport report,
                                     double currentRtoMs) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۳]");
    }
}