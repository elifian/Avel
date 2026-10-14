package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** ChaosLumen screens a menu style can dress. */
@ChaosApi.Since("0.1.0")
public enum LumenMenuScreen {
    /** Shader pack list. */
    PACKS,
    /** Options of the loaded pack; the only screen the pack's own menu section applies to. */
    OPTIONS,
    /** Mod override settings. */
    OVERRIDES
}
