package net;

public final class Tap {
    public record Ev(boolean data, int flags, int seq, int ack, int port, int fate, double cwnd, double ssthresh, String log) {}
    public static volatile java.util.function.Consumer<Ev> listener;

    public static void emit(Ev e) {
        var l = listener;
        if (l != null) l.accept(e);
    }
}
