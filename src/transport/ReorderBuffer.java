package transport;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
public class ReorderBuffer {
    public static final int DEFAULT_WINDOW_PACKETS = 1024;
    private int rcvBase;
    private final int windowPackets;
    private final TreeMap<Integer, byte[]> pending = new TreeMap<>();
    public ReorderBuffer(int initialExpectedSeq) {
        this(initialExpectedSeq, DEFAULT_WINDOW_PACKETS);
    }
    public ReorderBuffer(int initialExpectedSeq, int windowPackets) {
        this.rcvBase = initialExpectedSeq;
        this.windowPackets = windowPackets;
    }
    public int getRcvBase() { return rcvBase; }
    public boolean isInWindow(int seqNum) {
        return seqNum >= rcvBase && (long) seqNum < (long) rcvBase + windowPackets;
    }
    public boolean isDuplicate(int seqNum) {
        return seqNum < rcvBase || pending.containsKey(seqNum);
    }
    public int bufferedCount() { return pending.size(); }
    public List<byte[]> insertAndDrainContiguous(int seqNum, byte[] payload) {
        List<byte[]> ready = new ArrayList<>();
        if (!isInWindow(seqNum) || pending.containsKey(seqNum)) return ready;
        pending.put(seqNum, payload);
        byte[] chunk;
        while ((chunk = pending.remove(rcvBase)) != null) {
            ready.add(chunk);
            rcvBase++;
        }
        return ready;
    }
}
