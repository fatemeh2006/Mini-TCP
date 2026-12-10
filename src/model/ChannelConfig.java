package model;

public record ChannelConfig(double lossRate, double corruptRate, int delayMs, double reorderRate) {
    public boolean isValid() {
        return lossRate >= 0.0 && lossRate <= 1.0
                && corruptRate >= 0.0 && corruptRate <= 1.0
                && reorderRate >= 0.0 && reorderRate <= 1.0
                && delayMs >= 0;
    }
}