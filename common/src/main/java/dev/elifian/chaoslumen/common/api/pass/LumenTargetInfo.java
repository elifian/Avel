package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslumen.common.api.LumenApi;

/**
 * A render target of the loaded pack ({@code colortex0..15}, {@code depthtex0..2}, {@code shadowtex0..1},
 * {@code shadowcolor0..1}, {@code lumen_skyOverride}), as reported by {@link LumenApi#targets()}.
 *
 * @param name   sampler name packs and mod passes use
 * @param format texture format name ({@code RGBA16F}, {@code DEPTH32F}, …)
 * @param width  current width in pixels
 * @param height current height in pixels
 */
public record LumenTargetInfo(String name, String format, int width, int height) {
}
