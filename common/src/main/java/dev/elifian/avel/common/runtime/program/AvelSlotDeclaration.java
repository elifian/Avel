package dev.elifian.avel.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import org.jetbrains.annotations.Nullable;

/**
 * One texture, image or buffer a linked program variant reads or writes, as the program declares it. The executor turns
 * the declarations of a variant into an {@code AvelSlotTable} once per plan bind.
 *
 * @param name graph resource id ({@code colortex3}, {@code image.lut}, {@code bufferObject0}) or the
 *     {@link dev.elifian.avel.common.shader.host.AvelHostTexture#slName() name} of a host texture; a program translates
 *     its own sampler names before declaring them, so the executor never sees a pack dialect
 * @param binding texture unit, image unit or buffer binding point fixed by the program, or {@link #ASSIGNED} when the
 *     executor picks the unit and writes it into {@code uniform}
 * @param uniform pipeline uniform location of a sampler whose unit is {@link #ASSIGNED}; -1 for fixed bindings
 * @param isDepthCompare the shader samples with a shadow sampler type, so the slot gets a compare sampler whatever the
 *     resource's own sampler says
 * @param format format of an {@link ChaosGpuBindings.Kind#IMAGE IMAGE} slot, or null to take the format of the plan
 *     resource the slot names; null for every other kind
 * @param age frames back of the resource's contents the slot reads: 0 for this frame, 1 for a {@code previous} read
 *     of a history resource
 */
public record AvelSlotDeclaration(String name, ChaosGpuBindings.Kind kind, int binding, int uniform, boolean isDepthCompare, boolean writes, @Nullable ChaosGpuTextureFormat format, int age) {
    public static final int ASSIGNED = -1;
}
