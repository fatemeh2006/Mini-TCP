package model;

/** گزارش پایانی گیرنده برای تطبیق سلامت فایل (Integrity: MATCH/MISMATCH) */
public record IntegrityReport(long receivedBytes, int missingPackets, String sha256Hex) {}