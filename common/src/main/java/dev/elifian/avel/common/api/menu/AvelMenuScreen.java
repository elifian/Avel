package dev.elifian.avel.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Avel screens a menu style can dress. */
@ChaosApi.Since("0.1.0")
public enum AvelMenuScreen {
    /** Shader pack list. */
    PACKS,
    /** Options of the loaded pack; the only screen the pack's own menu section applies to. */
    OPTIONS,
    /** Mod override settings. */
    OVERRIDES,
    /** Avel and Minecraft video settings. */
    SETTINGS
}
