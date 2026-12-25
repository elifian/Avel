package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/** What a host binding knows about one vanilla shader or host pipeline: its class inputs and the keys of its batches. */
public final class AvelVanillaShader {
    static final AvelRenderStage PHASE_RENDER_STAGE = null;
    private static final int DRAW_PASS_COUNT = DrawPass.values().length;
    private static final Set<AvelWorldPhase> GBUFFERS_PHASES = gbuffersPhases();
    private static final Set<AvelWorldPhase> SHADOW_PHASES = EnumSet.of(AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.TERRAIN_TRANSLUCENT);
    private static final AvelVanillaShader[] NO_VARIANTS = new AvelVanillaShader[0];

    private final Object owner;
    private final @Nullable AvelProgramFamily providedFamily;
    private final List<AvelShaderInjection> shaderInjections;
    private final AvelRenderStage fixedRenderStage;
    /** Attributes of the shader's own format, which pick the requested program kind. */
    private final List<String> classAttributes;
    /** Whether the shader binds only host inputs ({@link AvelDrawClass#readsOnlyHostInputs}); variants are host-declared. */
    private final boolean readsOnlyHostInputs;
    private final AvelVertexLayout layout;
    /** Keys by phase, pass and whether the deferred passes have run; a resolved null keeps vanilla. */
    private final @Nullable AvelDrawKey[] keys = new AvelDrawKey[AvelWorldPhase.values().length * DRAW_PASS_COUNT * 2];
    private final boolean[] isKeyResolved = new boolean[this.keys.length];
    /** Same shader drawn with another vertex layout or extra injections; matched by identity, few per shader. */
    private AvelVanillaShader[] variants = NO_VARIANTS;
    /** Injections a variant adds over its base shader's, the identity {@link #variant} matches. */
    private List<AvelShaderInjection> extraInjections = List.of();

    AvelVanillaShader(Object owner, @Nullable AvelProgramFamily providedFamily, List<AvelShaderInjection> shaderInjections, AvelRenderStage fixedRenderStage, AvelVertexLayout layout, boolean readsOnlyHostInputs) {
        this(owner, providedFamily, shaderInjections, fixedRenderStage, layout.attributes(), readsOnlyHostInputs, layout);
    }

    private AvelVanillaShader(Object owner, @Nullable AvelProgramFamily providedFamily, List<AvelShaderInjection> shaderInjections, AvelRenderStage fixedRenderStage, List<String> classAttributes, boolean readsOnlyHostInputs, AvelVertexLayout layout) {
        this.owner = owner;
        this.providedFamily = providedFamily;
        this.shaderInjections = shaderInjections;
        this.fixedRenderStage = fixedRenderStage;
        this.classAttributes = classAttributes;
        this.readsOnlyHostInputs = readsOnlyHostInputs;
        this.layout = layout;
    }

    boolean isCurrentFor(Object binding) {
        return this.owner == binding;
    }

    @Nullable AvelProgramFamily providedFamily() {
        return this.providedFamily;
    }

    List<AvelShaderInjection> shaderInjections() {
        return this.shaderInjections;
    }

    List<String> classAttributes() {
        return this.classAttributes;
    }

    boolean readsOnlyHostInputs() {
        return this.readsOnlyHostInputs;
    }

    AvelVertexLayout layout() {
        return this.layout;
    }

    AvelRenderStage renderStage(AvelRenderStage phaseRenderStage) {
        return this.fixedRenderStage != PHASE_RENDER_STAGE ? this.fixedRenderStage : phaseRenderStage;
    }

    /**
     * Returns this shader drawn with another vertex layout and extra injections, cached by their identity: hosts pass the
     * layout and injection list they keep per object (ChaosLib effects, Flywheel programs, the plain block format).
     */
    AvelVanillaShader variant(AvelVertexLayout variantLayout, List<AvelShaderInjection> injections) {
        if (variantLayout == this.layout && injections.isEmpty()) return this;
        for (AvelVanillaShader variant : this.variants) {
            if (variant.layout == variantLayout && variant.extraInjections == injections) return variant;
        }
        List<AvelShaderInjection> combined = injections;
        if (!this.shaderInjections.isEmpty()) {
            combined = new ArrayList<>(this.shaderInjections);
            combined.addAll(injections);
        }
        AvelVanillaShader created = new AvelVanillaShader(this.owner, this.providedFamily, combined, this.fixedRenderStage, this.classAttributes, true, variantLayout);
        created.extraInjections = injections;
        this.variants = Arrays.copyOf(this.variants, this.variants.length + 1);
        this.variants[this.variants.length - 1] = created;
        return created;
    }


    /** Returns the interned key of this shader's batches, or null where the shader keeps vanilla. */
    @Nullable AvelDrawKey drawKey(String shaderName, AvelWorldPhase phase, DrawPass pass, boolean hasDeferredRun) {
        int index = (phase.ordinal() * DRAW_PASS_COUNT + pass.ordinal()) * 2 + (hasDeferredRun ? 1 : 0);
        if (!this.isKeyResolved[index]) {
            this.keys[index] = AvelDrawClass.vanillaKey(shaderName, this, phase, pass, hasDeferredRun);
            this.isKeyResolved[index] = true;
        }
        return this.keys[index];
    }

    /** Adds the key of every phase and pass the shader's batches draw in, for the plan warmup. */
    void collectDrawKeys(String shaderName, @Nullable AvelParticleOrdering particleOrdering, Collection<AvelDrawKey> keys) {
        for (AvelWorldPhase phase : GBUFFERS_PHASES) {
            boolean isAfterDeferred = phase.ordinal() > AvelWorldPhase.DEFERRED.ordinal();
            addDrawKey(drawKey(shaderName, phase, drawPass(false, isAfterDeferred, particleOrdering), isAfterDeferred), keys);
        }
        for (AvelWorldPhase phase : SHADOW_PHASES) addDrawKey(drawKey(shaderName, phase, DrawPass.SHADOW, false), keys);
    }

    /** Returns the pass vanilla batches draw in: particles after the deferred passes are translucent under mixed ordering. */
    static DrawPass drawPass(boolean isShadowPass, boolean haveDeferredPassesRun, @Nullable AvelParticleOrdering particleOrdering) {
        if (isShadowPass) return DrawPass.SHADOW;
        return haveDeferredPassesRun && particleOrdering == AvelParticleOrdering.MIXED ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private static void addDrawKey(@Nullable AvelDrawKey key, Collection<AvelDrawKey> keys) {
        if (key != null) keys.add(key);
    }

    private static Set<AvelWorldPhase> gbuffersPhases() {
        Set<AvelWorldPhase> phases = EnumSet.range(AvelWorldPhase.SKY, AvelWorldPhase.HAND_TRANSLUCENT);
        phases.remove(AvelWorldPhase.DEFERRED);
        return phases;
    }

    enum DrawPass {
        GBUFFERS, GBUFFERS_AFTER_DEFERRED, SHADOW
    }

    //#if MC < 26.3
    public interface Holder {
        AvelVanillaShader avel$vanillaShader();

        void avel$setVanillaShader(AvelVanillaShader shader);

        AvelCoreProgram avel$coreShader();

        /** Names of the uniforms and samplers the shader's definition declares. */
        List<String> avel$declaredBindings();
    }
    //#endif
}
