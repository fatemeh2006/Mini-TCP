package model;

import net.ChecksumUtil;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class Packet {
    public static final int HEADER_SIZE = 17;
    public static final int DEFAULT_MSS = 1000;

    public static final byte FLAG_SYN = 0x01;
    public static final byte FLAG_ACK = 0x02;
    public static final byte FLAG_FIN = 0x04;
    public static final byte FLAG_DATA = 0x08;
    public static final byte FLAG_META = 0x10;
    public static final byte FLAG_REPORT = 0x20;
    public static final byte FLAG_PROBE = 0x40;

    private int seqNum;
    private int ackNum;
    private byte flags;
    private int window;
    private int payloadLength;
    private int checksum;
    private byte[] payload;

    public Packet(int seqNum, int ackNum, byte flags, int window, byte[] payload) {
        this.seqNum = seqNum;
        this.ackNum = ackNum;
        this.flags = flags;
        this.window = window;
        this.payload = (payload != null) ? payload : new byte[0];
        this.payloadLength = this.payload.length;
        this.checksum = 0;
    }

    public boolean hasFlag(byte flag) {
        return (this.flags & flag) != 0;
    }

    public byte[] toBytes() {
        if (payloadLength > 0xFFFF) {
            throw new IllegalArgumentException("Payload too large for uint16 length field: " + payloadLength);
        }
        int totalLength = HEADER_SIZE + payloadLength;
        byte[] raw = new byte[totalLength];
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);

        buf.putInt(seqNum);
        buf.putInt(ackNum);
        buf.put(flags);
        buf.putInt(window);
        buf.putShort((short) payloadLength);
        buf.putShort((short) 0);

        if (payloadLength > 0 && payload != null) {
            buf.put(payload);
        }

        int computedChecksum = ChecksumUtil.compute(raw, totalLength);
        this.checksum = computedChecksum;
        raw[15] = (byte) ((computedChecksum >> 8) & 0xFF);
        raw[16] = (byte) (computedChecksum & 0xFF);

        return raw;
    }

    public static Packet fromBytes(byte[] raw, int length) {
        if (raw == null || length < HEADER_SIZE) {
            throw new IllegalArgumentException("Packet data shorter than minimum header size: " + length);
        }

        ByteBuffer buf = ByteBuffer.wrap(raw, 0, length).order(ByteOrder.BIG_ENDIAN);
        int seqNum = buf.getInt();
        int ackNum = buf.getInt();
        byte flags = buf.get();
        int window = buf.getInt();
        int payloadLen = buf.getShort() & 0xFFFF;
        int packetChecksum = buf.getShort() & 0xFFFF;

        int actualPayloadLen = Math.min(payloadLen, length - HEADER_SIZE);
        byte[] payloadData = new byte[actualPayloadLen];
        if (actualPayloadLen > 0) {
            buf.get(payloadData);
        }

        Packet packet = new Packet(seqNum, ackNum, flags, window, payloadData);
        packet.setChecksum(packetChecksum);
        return packet;
    }

    public int getSeqNum() {
        return seqNum;
    }

    public void setSeqNum(int seqNum) {
        this.seqNum = seqNum;
    }

    public int getAckNum() {
        return ackNum;
    }

    public void setAckNum(int ackNum) {
        this.ackNum = ackNum;
    }

    public byte getFlags() {
        return flags;
    }

    public void setFlags(byte flags) {
        this.flags = flags;
    }

    public int getWindow() {
        return window;
    }

    public void setWindow(int window) {
        this.window = window;
    }

    public int getPayloadLength() {
        return payloadLength;
    }

    public void setPayloadLength(int payloadLength) {
        this.payloadLength = payloadLength;
    }

    public int getChecksum() {
        return checksum;
    }

    public void setChecksum(int checksum) {
        this.checksum = checksum;
    }

    public byte[] getPayload() {
        return payload;
    }

    public void setPayload(byte[] payload) {
        this.payload = (payload != null) ? payload : new byte[0];
        this.payloadLength = this.payload.length;
    }
}
