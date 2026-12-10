package model;

public enum TransferMode {
    RAW, STOP_AND_WAIT, GBN, SR;

    public static TransferMode fromString(String value) {
        return switch (value.toLowerCase()) {
            case "raw" -> RAW;
            case "stop_and_wait" -> STOP_AND_WAIT;
            case "gbn" -> GBN;
            case "sr" -> SR;
            default -> throw new IllegalArgumentException("Unknown mode: " + value);
        };
    }
}