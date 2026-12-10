package model;

public class TransferStats {
    public enum Status { OK, CONNECTION_ERROR, INVALID_INPUT }
    public enum Integrity { MATCH, MISMATCH, NONE }

    public TransferMode mode;
    public Status status = Status.OK;
    public String fileName = "";
    public long fileSizeBytes = 0;

    public int packetsSent = 0;
    public int retransmissions = 0;
    public int fastRtx = 0;
    public int timeouts = 0;

    public double completionTimeSec = 0.0;
    public double throughputKiBs = 0.0;
    public double goodputKiBs = 0.0;

    public Double finalEstRttMs = null; // null یعنی چاپ '-'
    public Double finalRtoMs = null;
    public Integrity integrity = Integrity.NONE;
}