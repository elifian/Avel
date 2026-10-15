package dev.elifian.chaoslumen.common.api.hand;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Numeric first-person hand values a mod can override through LumenHandControl.set. */
@ChaosApi.Since("0.1.0")
public enum LumenHandValue {
    /**
     * Vertical field of view of the hand projection in degrees. Without an override it follows vanilla (70 degrees
     * changed by effects such as speed, not by the FOV setting).
     */
    FOV,
    /**
     * Share of the depth range the hands occupy, 0 < range <= 1; vanilla-like 0.125 by default. A
     * smaller range keeps held items in front of everything for packs reading the hand depth.
     */
    DEPTH_RANGE,
    /** Uniform scale of arms and held items around the camera; 1 by default. */
    SCALE
}
