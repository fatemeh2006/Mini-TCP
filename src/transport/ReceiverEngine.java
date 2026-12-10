package transport;

import model.FileMetadata;
import model.IntegrityReport;
import net.BoundedReceiveBuffer;
import net.UnreliableChannel;

import java.nio.file.Path;

/** مالک: [نفر ۲] | فاز ۱ (هسته دریافت برای raw, stop_and_wait, gbn) و توسعه در فاز ۲ (sr) */
public class ReceiverEngine {

    /** نتیجه دریافت فایل: گزارش SHA-256 به همراه بسته FIN دریافتی برای تحویل به ConnectionManager (نفر ۳) */
    public record ReceiveResult(IntegrityReport report, UnreliableChannel.ReceivedDatagram finPacket) {}

    /**
     * TODO [نفر ۲]:
     * - دریافت قطعات تا رسیدن بسته FLAG_FIN
     * - دور ریختن بسته با checksumValid == false و چاپ [CKSUM_ERR]
     * - در حالت raw: ذخیره قطعات سالم بدون تکرار به ترتیب شماره (بدون خالی‌گذاری)
     * - در stop_and_wait و gbn: پذیرش فقط بسته به ترتیب و ارسال Cumulative ACK؛ دور ریختن خارج از ترتیب و تکرار آخرین ACK
     * - در فاز ۲ (B1): اگر flowBuffer != null بود، فیلد window در ACK از flowBuffer.getAvailableBytes() پر شود
     * - در پایان: بستن فایل و محاسبه طول واقعی + هش SHA-256
     */
    public ReceiveResult receiveFile(
            FileMetadata metadata,
            int expectedFirstSeq,
            UnreliableChannel channel,
            Path outputFilePath,
            BoundedReceiveBuffer flowBuffer // در فاز ۱ null پاس داده می‌شود؛ در فاز ۲ (B1) فعال می‌شود
    ) throws Exception {
        throw new UnsupportedOperationException("TODO [نفر ۲]");
    }
}