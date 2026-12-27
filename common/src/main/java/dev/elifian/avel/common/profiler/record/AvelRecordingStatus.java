package dev.elifian.avel.common.profiler.record;

/** Progress of one recording for the overlay. The render thread owns it until the stop; the writer thread then reports the outcome. */
public final class AvelRecordingStatus {
    private final long startNanos;
    private int lagCount;
    private volatile State state = State.RECORDING;

    AvelRecordingStatus(long startNanos) {
        this.startNanos = startNanos;
    }

    public long startNanos() {
        return this.startNanos;
    }

    public int lagCount() {
        return this.lagCount;
    }

    public State state() {
        return this.state;
    }

    void countLag() {
        this.lagCount++;
    }

    void enter(State next) {
        this.state = next;
    }

    public enum State {
        RECORDING,
        SAVING,
        SAVED,
        FAILED
    }
}
