package congestion;

import model.Packet;

public class TcpTahoeController extends TcpRenoController {

    public TcpTahoeController(double initialSsthresh) {
        super(initialSsthresh);
    }

    public TcpTahoeController() {
        super(Packet.DEFAULT_MSS, 16 * Packet.DEFAULT_MSS);
    }

    @Override
    public synchronized void onTripleDupAck() {
        ssthresh = Math.max(1.0, cwnd / 2.0);
        cwnd = 1.0;
        dupAckCount = 0;
        state = State.SLOW_START;
        recordSample(Event.TRIPLE_DUP_ACK);
    }
}
