package dev.elifian.chaoslumen.common.api.post;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import java.util.List;

/**
 * Ordered effects applied after the completed pack frame and before the GUI. Effects run by ascending priority, with
 * vanilla entity-view effects included at VANILLA_ENTITY_EFFECT_PRIORITY.
 */
@ChaosApi.Since("0.1.0")
public interface LumenPostEffects {
    /** Owner reported for the vanilla entity view effect. */
    String VANILLA_OWNER = "minecraft";
    /** Id of the vanilla entity view effect in .stack(). */
    String VANILLA_ENTITY_EFFECT = "minecraft:entity_effect";
    /** Stack position of the vanilla entity view effect. */
    int VANILLA_ENTITY_EFFECT_PRIORITY = 0;

    /** Adds effect to the stack; adding an id the owner already uses replaces that effect. */
    void add(LumenOverride override, LumenPostEffect effect);

    /** Removes owner's effect effectId, fading out over the override's fade-out time. */
    void remove(String owner, String effectId);

    boolean isApplied(String owner, String effectId);

    /** Effects of the last frame in execution order, including the vanilla entity view effect when it ran. */
    List<LumenPostEffectInfo> stack();
}
