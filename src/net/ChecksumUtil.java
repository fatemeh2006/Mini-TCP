package net;

import model.Packet;
import java.nio.ByteBuffer;

public class ChecksumUtil {

    public static int compute(byte[] packetBytes, int length) {
        if (packetBytes == null || length <= 0) {
            return 0;
        }

        long sum = 0;
        int i = 0;

        while (i < length) {

            int b1 = (i == 15 && i < Packet.HEADER_SIZE) ? 0 : (packetBytes[i] & 0xFF);
            int b2 = 0;
            if (i + 1 < length) {
                b2 = ((i + 1) == 16 && (i + 1) < Packet.HEADER_SIZE) ? 0 : (packetBytes[i + 1] & 0xFF);
            }

            int word16 = (b1 << 8) | b2;
            sum += word16;

            while ((sum >> 16) > 0) {
                sum = (sum & 0xFFFF) + (sum >> 16);
            }
            i += 2;
        }

        return (int) ((~sum) & 0xFFFF);

    }

    public static boolean verify(byte[] packetBytes, int length) {
        if (packetBytes == null || length < Packet.HEADER_SIZE) {
            return false;
        }

        int expectedChecksum = compute(packetBytes, length);
        int actualChecksum = ((packetBytes[15] & 0xFF) << 8) | (packetBytes[16] & 0xFF);
        return expectedChecksum == actualChecksum;
    }
}
