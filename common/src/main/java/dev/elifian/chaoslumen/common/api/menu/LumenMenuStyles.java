package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * Mod styles of the ChaosLumen menus, applied over the defaults and over the pack's own menu section. Styles stack by
 * ascending override priority (ties: earlier first): later styles draw their layers on top and win colour conflicts.
 * The fade weight of an override scales its layer opacity and blends its colours from the ones below.
 */
@ChaosApi.Since("0.1.0")
public interface LumenMenuStyles {
    /** Adds style; adding an id the owner already uses replaces that style. */
    void add(LumenOverride override, LumenMenuStyle style);

    /** Removes owner's style styleId, fading out over the override's fade-out time. */
    void remove(String owner, String styleId);

    boolean isApplied(String owner, String styleId);
}
