package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslumen.common.api.LumenApi;
import net.minecraft.network.chat.Component;

/**
 * One live override, as listed by {@link LumenApi#activeOverrides()} (the settings screen's mod overrides section).
 *
 * @param owner           owner of the override
 * @param kind            which control the override was set through
 * @param target          overridden target: scene value, element, program name or inserted pass id
 * @param value           override value, localized for display
 * @param priority        precedence
 * @param weight          current weight 0..1
 * @param remainingMillis time until a timed override ends, {@code -1} for permanent ones
 * @param isEffective     whether it wins (discrete targets) or contributes (blended values, passes) this frame;
 *                        {@code false} when overruled or when the player blocked the owner or this target
 */
public record LumenOverrideInfo(String owner, Kind kind, String target, Component value, int priority, float weight,
        long remainingMillis, boolean isEffective) {
    /** Control surface an override belongs to. */
    public enum Kind {
        /** A {@link LumenSceneValue} set through {@link LumenSceneControl}. */
        SCENE,
        /** A {@link LumenSkyElement} mode set through {@link LumenElementControl}. */
        ELEMENT,
        /** A pack program switched off or replaced through {@link LumenProgramControl}. */
        PROGRAM,
        /** A mod pass inserted through {@link LumenProgramControl#insert}. */
        PASS,
        /** An effect of the post-effect stack ({@code LumenPostEffects}). */
        POST,
        /** A first-person hand value ({@code LumenHandControl}). */
        HAND,
        /** A lightmap generator ({@code LumenLightmap}). */
        LIGHTMAP,
        /** A per-object glow, outline or dissolve ({@code LumenObjectEffects}). */
        OBJECT
    }
}
