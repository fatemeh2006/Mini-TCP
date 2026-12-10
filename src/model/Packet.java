package model;

/** مالک: [نفر ۱] | فاز ۱ (M1) */
public class Packet {
    public static final int HEADER_SIZE = 17; // 4 + 4 + 1 + 4 + 2 + 2
    public static final int DEFAULT_MSS = 1000;

    // پرچم‌های اجباری سند
    public static final byte FLAG_SYN    = 0x01;
    public static final byte FLAG_ACK    = 0x02;
    public static final byte FLAG_FIN    = 0x04;
    public static final byte FLAG_DATA   = 0x08;

    // پرچم‌های کنترلی کمکی (۴ بیت بالای flags)
    public static final byte FLAG_META   = 0x10; // تبادل FileMetadata (نفر ۳)
    public static final byte FLAG_REPORT = 0x20; // ارسال IntegrityReport (نفر ۳)
    public static final byte FLAG_PROBE  = 0x40; // کاوش Zero Window Probe در B1 (نفر ۱)

    private int seqNum;       // uint32 (4 bytes)
    private int ackNum;       // uint32 (4 bytes)
    private byte flags;       // uint8  (1 byte)
    private int window;       // uint32 (4 bytes) - rwnd به بایت
    private short payloadLen; // uint16 (2 bytes)
    private short checksum;   // uint16 (2 bytes)
    private byte[] payload;

    public Packet(int seqNum, int ackNum, byte flags, int window, byte[] payload) {
        this.seqNum = seqNum;
        this.ackNum = ackNum;
        this.flags = flags;
        this.window = window;
        this.payload = (payload != null) ? payload : new byte[0];
        this.payloadLen = (short) this.payload.length;
    }

    public boolean hasFlag(byte flag) { return (this.flags & flag) != 0; }

    /** TODO [نفر ۱]: سریال‌سازی هدر و داده با ByteBuffer (Big-Endian) + پر کردن Checksum */
    public byte[] toBytes() {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }

    /** TODO [نفر ۱]: بازسازی Packet از آرایه بایت دریافتی UDP */
    public static Packet fromBytes(byte[] raw, int length) {
        throw new UnsupportedOperationException("TODO [نفر ۱]");
    }

    // Getters & Setters
    public int getSeqNum() { return seqNum; }
    public int getAckNum() { return ackNum; }
    public byte getFlags() { return flags; }
    public int getWindow() { return window; }
    public int getPayloadLen() { return Short.toUnsignedInt(payloadLen); }
    public short getChecksum() { return checksum; }
    public void setChecksum(short checksum) { this.checksum = checksum; }
    public byte[] getPayload() { return payload; }
}