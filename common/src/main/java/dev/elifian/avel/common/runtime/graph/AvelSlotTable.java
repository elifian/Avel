package dev.elifian.avel.common.runtime.graph;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSamplerObject;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import org.jetbrains.annotations.Nullable;

/**
 * Binding slots of one program variant in one step, resolved when the plan binds: parallel arrays indexed by slot,
 * read on every bind of the step or batch without name matching. Immutable; built and closed with its
 * {@link AvelBoundPlan}, which owns the sampler objects.
 *
 * <p>{@link #index(int)} means, by {@link #source(int)}:
 * <ul>
 *     <li>{@link Source#PLAN}: position in the step's {@code AvelPlanStep.Run.accesses()}, resolved per frame through
 *     {@code AvelPlanState.texture} so pair sides and history ages follow the frame;</li>
 *     <li>{@link Source#FIXED}: position in the bound plan's fixed textures (noise, white, black, custom textures, the
 *     block atlas), resolved at bind;</li>
 *     <li>{@link Source#FRAME}: position in the bound plan's per-frame textures (lightmap, sky override, screen copy,
 *     moved blocks, provider textures), refilled at frame begin;</li>
 *     <li>{@link Source#BATCH}: ordinal of {@link BatchTexture}, taken from the host batch;</li>
 *     <li>{@link Source#SHADER_TEXTURE}: index of the texture the host bound for its own shader.</li>
 * </ul>
 */
public final class AvelSlotTable {
    public enum Source { PLAN, FIXED, FRAME, BATCH, SHADER_TEXTURE }

    public enum BatchTexture { ALBEDO, NORMALS, SPECULAR }

    /** Slot name of the textures a host shader binds, followed by their index: {@code avel_shaderTexture0}. */
    public static final String SHADER_TEXTURE_PREFIX = "avel_shaderTexture";

    private final ChaosGpuBindings.Kind[] kinds;
    private final int[] bindings;
    private final int[] uniforms;
    private final Source[] sources;
    private final int[] indices;
    private final @Nullable ChaosGpuSamplerObject[] samplers;
    private final boolean[] writes;
    private final @Nullable ChaosGpuTextureFormat[] formats;

    /**
     * Takes ownership of the arrays, which all have one entry per slot.
     *
     * @param bindings unit or binding point of each slot, already chosen for assigned slots
     * @param uniforms sampler uniform to write the chosen unit into, -1 for fixed bindings
     * @param samplers sampler object of texture slots, null where the texture's own sampler applies
     * @param formats image format of image slots, null elsewhere
     */
    AvelSlotTable(ChaosGpuBindings.Kind[] kinds, int[] bindings, int[] uniforms, Source[] sources, int[] indices, @Nullable ChaosGpuSamplerObject[] samplers, boolean[] writes, @Nullable ChaosGpuTextureFormat[] formats) {
        this.kinds = kinds;
        this.bindings = bindings;
        this.uniforms = uniforms;
        this.sources = sources;
        this.indices = indices;
        this.samplers = samplers;
        this.writes = writes;
        this.formats = formats;
    }

    public int size() {
        return this.kinds.length;
    }

    public ChaosGpuBindings.Kind kind(int slot) {
        return this.kinds[slot];
    }

    public int binding(int slot) {
        return this.bindings[slot];
    }

    public int uniform(int slot) {
        return this.uniforms[slot];
    }

    public Source source(int slot) {
        return this.sources[slot];
    }

    public int index(int slot) {
        return this.indices[slot];
    }

    public @Nullable ChaosGpuSamplerObject sampler(int slot) {
        return this.samplers[slot];
    }

    public boolean writes(int slot) {
        return this.writes[slot];
    }

    public @Nullable ChaosGpuTextureFormat format(int slot) {
        return this.formats[slot];
    }
}
