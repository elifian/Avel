package dev.elifian.avel.common.profiler.record;

public final class AvelProfileFormat {
    public static final String EXTENSION = ".clprof";
    /** Metadata key of the selected pack; written again mid-file when the pack changes during a recording. */
    public static final String PACK_KEY = "pack";
    static final byte[] MAGIC = {'C', 'L', 'P', 'R', 'O', 'F'};
    static final int VERSION = 1;
    static final int END = 0;
    static final int META = 1;
    static final int SCOPE = 2;
    static final int STACK_FRAME = 3;
    static final int STACK = 4;
    static final int TIMELINE = 5;
    static final int FRAME = 6;
    static final int SAMPLES = 7;

    private AvelProfileFormat() {
    }
}
