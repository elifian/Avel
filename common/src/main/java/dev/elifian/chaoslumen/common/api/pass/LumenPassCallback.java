package dev.elifian.chaoslumen.common.api.pass;

/** Java implementation of a {@link LumenModPass#callback callback pass}; render thread. */
@FunctionalInterface
public interface LumenPassCallback {
    /** Runs the pass for the current frame with the pack's render targets. */
    void run(LumenPassContext context);
}
