package dev.elifian.chaoslumen.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.function.IntSupplier;

/**
 * Shadow casting of a {@link LumenGeometrySource}.
 *
 * @param program pack file stem such as dh_shadow, compiled like shadow_solid
 * @param enabledFlag shaders.properties key that lets the pack turn casting off
 * @param caster runs inside the shadow pass after opaque terrain and draws through {@link LumenGeometry#begin}
 *        with {@link LumenGeometryLayer#SHADOW}
 * @param reach distance in blocks the source extends to; shadow planes a pack ties to the render distance (-1)
 *        cover the largest reach
 */
@ChaosApi.Since("0.1.0")
public record LumenGeometryShadow(String program, String enabledFlag, Runnable caster, IntSupplier reach) {
}
