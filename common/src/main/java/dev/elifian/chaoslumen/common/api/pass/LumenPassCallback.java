package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Java implementation of a callback pass; render thread. */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface LumenPassCallback {
    /** Runs the pass for the current frame with the pack's render targets. */
    void run(LumenPassContext context);
}
