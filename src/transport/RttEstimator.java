package transport;

public class RttEstimator {

    private static final double ALPHA = 0.125;
    private static final double BETA = 0.25;
    private static final long INITIAL_RTO_MS = 500;
    private static final long MIN_RTO_MS = 50;
    private static final long MAX_RTO_MS = 60000;

    private double estRttMs = -1;
    private double devRttMs = 0;
    private boolean hasSample = false;
    private int backoffMultiplier = 1;

    public synchronized void recordSample(double sampleRttMs) {
        if (!hasSample) {
            estRttMs = sampleRttMs;
            devRttMs = sampleRttMs / 2.0;
            hasSample = true;
        } else {
            devRttMs = (1.0 - BETA) * devRttMs + BETA * Math.abs(sampleRttMs - estRttMs);
            estRttMs = (1.0 - ALPHA) * estRttMs + ALPHA * sampleRttMs;
        }
        backoffMultiplier = 1;
    }

    public synchronized void onTimeout() {
        backoffMultiplier = Math.min(backoffMultiplier * 2, 64);
    }

    public synchronized void resetBackoff() {
        backoffMultiplier = 1;
    }

    public synchronized long getRtoMs() {
        if (!hasSample) {
            return INITIAL_RTO_MS * backoffMultiplier;
        }
        long baseRto = (long) Math.ceil(estRttMs + 4.0 * devRttMs);
        long computed = Math.max(MIN_RTO_MS, baseRto) * backoffMultiplier;
        return Math.min(MAX_RTO_MS, computed);
    }

    public synchronized double getEstRttMs() {
        return estRttMs;
    }

    public synchronized double getDevRttMs() {
        return devRttMs;
    }

    public synchronized boolean hasSample() {
        return hasSample;
    }
}
