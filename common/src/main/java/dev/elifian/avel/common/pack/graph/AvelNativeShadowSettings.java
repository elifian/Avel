package dev.elifian.avel.common.pack.graph;

import java.util.OptionalDouble;

/**
 * The {@code shadow { }} block of a native pack folded for one load: how the host sizes, places and fills the shadow map.
 * Keys the block leaves out keep the {@link #DEFAULTS}, the host's values for classic packs.
 *
 * @param resolution side of the shadow map in texels
 * @param distance reach of the shadow view from the camera in blocks
 * @param renderDistanceMul shadow distance as a multiple of the render distance; negative keeps {@code distance}
 * @param entityDistanceMul part of the shadow distance within which entities and block entities cast
 * @param distortion the {@code d} the shadow vertex stage passes to {@code avel.distortShadow}, from 0 up to but not
 *        including 1; empty when the pack distorts differently, so a cached map is restored whole
 * @param hardwareFiltering whether {@code shadowtex0HW/1HW} compare depth in hardware
 */
public record AvelNativeShadowSettings(int resolution, float distance, float renderDistanceMul, float entityDistanceMul, OptionalDouble distortion, boolean hardwareFiltering, boolean terrain, boolean translucent, boolean entities, boolean player, boolean blockEntities, boolean distant) {
    public static final AvelNativeShadowSettings DEFAULTS = new AvelNativeShadowSettings(1024, 160.0f, -1.0f, 1.0f, OptionalDouble.empty(), false, true, true, true, true, true, true);
}
