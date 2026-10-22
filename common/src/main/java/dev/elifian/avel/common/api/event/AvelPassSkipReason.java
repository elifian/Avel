package dev.elifian.avel.common.api.event;

import dev.elifian.avel.common.api.control.AvelProgramControl;
import dev.elifian.chaoslib.common.api.ChaosApi;

/** Why a pack pass did not run, reported by AvelListener.passSkipped. */
@ChaosApi.Since("0.1.0")
public enum AvelPassSkipReason {
    /** Switched off through AvelProgramControl.setEnabled. */
    DISABLED,
    /** A listener returned false from AvelListener.beforePass. */
    CANCELLED
}
