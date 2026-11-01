package dev.elifian.avel.common.api.region;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Chooses the pack passes that skip region windows. A skipped pass leaves the window as the pass found it:
 * ping-pong targets carry the window over unchanged.
 */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface AvelRegionPassPolicy {
    /** Whether pass of stage does not run inside region windows; called once per pass and frame. */
    boolean skipsInRegion(String pass, AvelStage stage);
}
