package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.LumenApi;
import net.minecraft.network.chat.Component;

/**
 * One live override, as listed by LumenApi.activeOverrides() (the settings screen's mod overrides section).
 *
 * @param owner           owner of the override
 * @param kind            which control the override was set through
 * @param target          overridden target: scene value, element, program name or inserted pass id
 * @param value           override value, localized for display
 * @param priority        precedence
 * @param weight          current weight 0..1
 * @param remainingMillis time until a timed override ends, -1 for permanent ones
 * @param isEffective     whether it wins (discrete targets) or contributes (blended values, passes) this frame;
 *                        false when overruled or when the player blocked the owner or this target
 */
@ChaosApi.Since("0.1.0")
public record LumenOverrideInfo(String owner, Kind kind, String target, Component value, int priority, float weight,
        long remainingMillis, boolean isEffective) {
    /** Control surface an override belongs to. */
    public enum Kind {
        SCENE,
        ELEMENT,
        PROGRAM,
        PASS,
        POST,
        HAND,
        LIGHTMAP,
        OBJECT,
        MENU
    }
}
