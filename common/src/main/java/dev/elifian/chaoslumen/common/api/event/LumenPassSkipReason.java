package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;

/** Why a pack pass did not run, reported by LumenListener.passSkipped. */
public enum LumenPassSkipReason {
    /** Switched off through LumenProgramControl.setEnabled. */
    DISABLED,
    /** A listener returned false from LumenListener.beforePass. */
    CANCELLED
}
