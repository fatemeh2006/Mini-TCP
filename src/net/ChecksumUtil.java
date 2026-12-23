package net;

public class ChecksumUtil {

 public static int compute(byte[] packetBytes, int length) {
  if (packetBytes == null || length <= 0) {
   return 0;
  }
  int sum = 0;
  for (int i = 0; i < length; i += 2) {
   int hi = (i == 15 || i == 16) ? 0 : packetBytes[i] & 0xFF;
   int lo = (i + 1 >= length || i + 1 == 15 || i + 1 == 16) ? 0 : packetBytes[i + 1] & 0xFF;
   sum += (hi << 8) | lo;
   sum = (sum & 0xFFFF) + (sum >>> 16);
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
