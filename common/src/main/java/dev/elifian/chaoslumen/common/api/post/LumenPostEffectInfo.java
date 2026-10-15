package dev.elifian.chaoslumen.common.api.post;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * One effect of the current post-effect stack, as listed by LumenPostEffects.stack().
 *
 * @param owner    owner of the effect (minecraft for the vanilla entity view effect)
 * @param id       effect id
 * @param kind     shader or post chain
 * @param blend    how it combines with the image below
 * @param priority stack position: lower priorities run first, higher ones are applied on top
 * @param weight   effective weight this frame (override fade times strength), 0..1
 */
@ChaosApi.Since("0.1.0")
public record LumenPostEffectInfo(String owner, String id, LumenPostEffect.Kind kind, LumenPostBlend blend,
        int priority,
        float weight) {
}
