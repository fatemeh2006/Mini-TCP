package net;

public class ChecksumUtil {

    public static int compute(byte[] packetBytes, int length) {
        if (packetBytes == null || length <= 0) {
            return 0;
        }

        int sum = 0;
        int i = 0;

        while (i < length) {
            int byte1;
            int byte2;

            if (i == 15) {
                byte1 = 0;
                byte2 = 0;
            } else if (i + 1 == 15) {
                byte1 = packetBytes[i] & 0xFF;
                byte2 = 0;
            } else {
                byte1 = packetBytes[i] & 0xFF;
                byte2 = (i + 1 < length) ? (packetBytes[i + 1] & 0xFF) : 0;
            }

            int word = (byte1 << 8) | byte2;
            sum += word;

            while ((sum >> 16) > 0) {
                sum = (sum & 0xFFFF) + (sum >> 16);
            }

            i += 2;
        }

        return (~sum) & 0xFFFF;
    }

    public static boolean verify(byte[] packetBytes, int length) {
        if (packetBytes == null || length < 17) {
            return false;
        }

        int actualChecksum = ((packetBytes[15] & 0xFF) << 8) | (packetBytes[16] & 0xFF);
        int computedChecksum = compute(packetBytes, length);

        return actualChecksum == computedChecksum;
    }
}
