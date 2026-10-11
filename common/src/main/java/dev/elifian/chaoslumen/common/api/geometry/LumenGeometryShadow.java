package dev.elifian.chaoslumen.common.api.geometry;

import java.util.function.IntSupplier;

/**
 * Shadow casting of a {@link LumenGeometrySource}. {@code program} is a pack file stem (such as {@code dh_shadow})
 * compiled like {@code shadow_solid}; {@code enabledFlag} is a {@code shaders.properties} key that lets the pack turn the
 * casting off. {@code caster} runs inside the shadow pass after opaque terrain and draws through
 * {@link LumenGeometry#begin} with {@link LumenGeometryLayer#SHADOW}. {@code reach} is the distance in blocks the
 * source extends to; shadow planes a pack ties to the render distance ({@code -1}) cover the largest reach.
 */
public record LumenGeometryShadow(String program, String enabledFlag, Runnable caster, IntSupplier reach) {
}
