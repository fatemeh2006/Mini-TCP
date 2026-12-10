package model;

/** اطلاعات توافقی پیش از شروع ارسال داده (نام پایه، سایز، مود و تاخیر برگشت) */
public record FileMetadata(String fileName, long fileSizeBytes, TransferMode mode, int returnDelayMs) {}