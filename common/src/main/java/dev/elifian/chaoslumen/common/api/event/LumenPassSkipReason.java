package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslumen.common.api.control.LumenProgramControl;

/** Why a pack pass did not run, reported by {@link LumenListener#passSkipped}. */
public enum LumenPassSkipReason {
    /** Switched off through {@link LumenProgramControl#setEnabled}. */
    DISABLED,
    /** A listener returned {@code false} from {@link LumenListener#beforePass}. */
    CANCELLED
}
