package dev.elifian.chaoslumen.common.api.post;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import java.util.List;

/**
 * Ordered post-effect stack applied to the finished frame of the active pack: after {@code final}, the sky override
 * composite, {@code EXPOSURE} and the mod passes inserted after {@code final}, before the GUI. Effects run in
 * ascending {@link LumenOverride#priority() priority} (ties: earlier added first), so higher priorities are applied on
 * top. Each effect is weighted by its override's fade weight times its strength; a weight of 0 skips it.
 *
 * <p>Vanilla's entity view effect ({@code GameRenderer}'s creeper/spider/enderman post chain, also used by spectator
 * mode) joins the stack as {@link #VANILLA_ENTITY_EFFECT} at {@link #VANILLA_ENTITY_EFFECT_PRIORITY} while it is
 * active, so mods order their effects below or above it instead of racing it.</p>
 *
 * <p>All methods must be called on the render thread. Players can block owners and single effects
 * ({@code post:<id>}) in the Mod Overrides screen like every other override.</p>
 */
public interface LumenPostEffects {
    /** Owner reported for the vanilla entity view effect. */
    String VANILLA_OWNER = "minecraft";
    /** Id of the vanilla entity view effect in {@link #stack()}. */
    String VANILLA_ENTITY_EFFECT = "minecraft:entity_effect";
    /** Stack position of the vanilla entity view effect. */
    int VANILLA_ENTITY_EFFECT_PRIORITY = 0;

    /** Adds {@code effect} to the stack; adding an id the owner already uses replaces that effect. */
    void add(LumenOverride override, LumenPostEffect effect);

    /** Removes {@code owner}'s effect {@code effectId}, fading out over the override's fade-out time. */
    void remove(String owner, String effectId);

    /** Whether {@code owner}'s effect {@code effectId} contributes to the current frame. */
    boolean isApplied(String owner, String effectId);

    /** Effects of the last frame in execution order, including the vanilla entity view effect when it ran. */
    List<LumenPostEffectInfo> stack();
}
