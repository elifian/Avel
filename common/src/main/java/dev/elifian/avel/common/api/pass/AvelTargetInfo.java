package dev.elifian.avel.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.api.AvelApi;

/**
 * A render target of the loaded pack (colortex0..15, depthtex0..2, shadowtex0..1,
 * shadowcolor0..1, avel_skyOverride), as reported by AvelApi.targets().
 *
 * @param name   sampler name packs and mod passes use
 * @param format texture format name (RGBA16F, DEPTH32F, …)
 * @param width  current width in pixels
 * @param height current height in pixels
 */
@ChaosApi.Since("0.1.0")
public record AvelTargetInfo(String name, String format, int width, int height) {
}
