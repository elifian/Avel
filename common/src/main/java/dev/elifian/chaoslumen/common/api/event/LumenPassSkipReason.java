package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;

/** Why a pack pass did not run, reported by LumenListener.passSkipped. */
@ChaosApi.Since("0.1.0")
public enum LumenPassSkipReason {
    /** Switched off through LumenProgramControl.setEnabled. */
    DISABLED,
    /** A listener returned false from LumenListener.beforePass. */
    CANCELLED
}
