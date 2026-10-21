package dev.elifian.avel.common.runtime.post;

import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.post.AvelPostBlend;
import dev.elifian.avel.common.api.post.AvelPostEffect;
import dev.elifian.avel.common.api.post.AvelPostEffectInfo;
//#if MC < 26.3
import dev.elifian.avel.common.api.post.AvelPostEffects;
//#endif
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
//#if MC < 26.3
import dev.elifian.avel.common.mixin.post.client.GameRendererPostEffectAccessor;
//#endif
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl.AppliedPostEffect;
import dev.elifian.avel.common.runtime.effect.AvelScreenCopy;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
//#endif
import dev.elifian.avel.common.runtime.pass.AvelFullscreenPass;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
//#if MC < 26.3
import dev.elifian.avel.common.world.hook.AvelPostHooks;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import java.util.ArrayList;
import java.util.EnumMap;
//#if MC >= 26.3
//$$ import java.util.HashSet;
//#endif
import java.util.List;
import java.util.Map;
//#if MC >= 26.3
//$$ import java.util.Set;
//$$ import java.util.function.Consumer;
//#else
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
//#endif

public final class AvelPostStack {
    private static final String BELOW_TIMES_REMAINING_SHADER = "runtime/post/below_weighted_by_remaining.fsh";
    private static final String BELOW_WITH_WEIGHT_SHADER = "runtime/post/below_with_effect_weight.fsh";
    private static final String BELOW_TIMES_WEIGHT_SHADER = "runtime/post/below_scaled_by_weight.fsh";
    private static final String BLEND_LABEL = "avel post blend";
    private static final String STACK_SCOPE = "post effects";
    private static final int POST_WEIGHT = AvelFrameLayout.offset("avelPostWeight");
    private static final float FULL_WEIGHT = 1.0f;
    private static final long VANILLA_SEQUENCE = Long.MIN_VALUE;

    private final ChaosGpuRenderState mixWithBelowState = AvelPassStates.overlayState(blend(ChaosGpuBlend.Factor.SRC_ALPHA, ChaosGpuBlend.Factor.ONE_MINUS_SRC_ALPHA));
    private final ChaosGpuRenderState addEffectToBelowState = AvelPassStates.overlayState(blend(ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.SRC_ALPHA));
    private final ChaosGpuRenderState multiplyEffectByBelowState = AvelPassStates.overlayState(blend(ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.SRC_COLOR));
    private final ChaosGpuRenderState addRemainingBelowState = AvelPassStates.overlayState(blend(ChaosGpuBlend.Factor.SRC_ALPHA, ChaosGpuBlend.Factor.ONE));
    private final ChaosGpuExecutor executor;
    private final AvelProgramLibrary library;
    private final AvelFullscreenPass fullscreenPass;
    private final AvelModPasses modPasses;
    private final AvelScreenCopy screenCopy;
    private final AvelUniformBlocks uniformBlocks;
    //#if MC >= 26.3
    //$$ private final Set<String> reportedPostChains = new HashSet<>();
    //$$ private final Consumer<String> problemReporter;
    //#else
    private final AvelMainTargetRedirect mainTarget;
    //#endif
    private final AvelPostEffectsImpl postEffects;
    //#if MC < 26.3
    private final AvelPostChains postChains;
    //#endif
    private final AvelProfiler profiler;
    //#if MC < 26.3
    private final ChaosGpuHostState hostStateBeforeChain = new ChaosGpuHostState();
    //#endif
    private final Map<BlendProgram, AvelProgram> blendPrograms = new EnumMap<>(BlendProgram.class);
    private final List<AvelPostEffectInfo> executed = new ArrayList<>();

    //#if MC >= 26.3
    //$$ public AvelPostStack(ChaosGpuExecutor executor, AvelProgramLibrary library, AvelFullscreenPass fullscreenPass, AvelModPasses modPasses, AvelScreenCopy screenCopy, AvelUniformBlocks uniformBlocks, AvelPostEffectsImpl postEffects, Consumer<String> problemReporter, AvelProfiler profiler) {
    //#else
    public AvelPostStack(ChaosGpuExecutor executor, AvelProgramLibrary library, AvelFullscreenPass fullscreenPass, AvelModPasses modPasses, AvelScreenCopy screenCopy, AvelUniformBlocks uniformBlocks, AvelMainTargetRedirect mainTarget, AvelPostEffectsImpl postEffects, AvelPostChains postChains, AvelProfiler profiler) {
    //#endif
        this.executor = executor;
        this.library = library;
        this.fullscreenPass = fullscreenPass;
        this.modPasses = modPasses;
        this.screenCopy = screenCopy;
        this.uniformBlocks = uniformBlocks;
        //#if MC >= 26.3
        //$$ this.problemReporter = problemReporter;
        //#else
        this.mainTarget = mainTarget;
        //#endif
        this.postEffects = postEffects;
        //#if MC < 26.3
        this.postChains = postChains;
        //#endif
        this.profiler = profiler;
    }

    public void applyOverMainTarget() {
        this.executed.clear();
        List<AppliedPostEffect> stack = stackWithVanillaEffect();
        if (!stack.isEmpty()) {
            int stackScope = this.profiler.begin(AvelProfileKind.EXTERNAL, STACK_SCOPE);
            stack.forEach(this::apply);
            writePostWeight(FULL_WEIGHT);
            this.profiler.end(stackScope);
        }
        this.postEffects.recordExecutedStack(this.executed);
    }

    public void close() {
        //#if MC < 26.3
        this.postChains.close();
        //#endif
    }

    private List<AppliedPostEffect> stackWithVanillaEffect() {
        //#if MC >= 26.3
        //$$ return this.postEffects.applied();
        //#else
        List<AppliedPostEffect> applied = this.postEffects.applied();
        ResourceLocation vanillaEffect = activeVanillaEntityEffect();
        if (vanillaEffect == null) return applied;
        List<AppliedPostEffect> stack = new ArrayList<>(applied.size() + 1);
        AppliedPostEffect vanilla = new AppliedPostEffect(AvelPostEffects.VANILLA_OWNER, AvelPostEffect.postChain(AvelPostEffects.VANILLA_ENTITY_EFFECT, vanillaEffect), AvelPostEffects.VANILLA_ENTITY_EFFECT_PRIORITY, VANILLA_SEQUENCE, FULL_WEIGHT);
        int insertAt = 0;
        while (insertAt < applied.size() && applied.get(insertAt).priority() < AvelPostEffects.VANILLA_ENTITY_EFFECT_PRIORITY) {
            insertAt++;
        }
        stack.addAll(applied);
        stack.add(insertAt, vanilla);
        return stack;
        //#endif
    }

    //#if MC < 26.3
    private static ResourceLocation activeVanillaEntityEffect() {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        PostChain effect = gameRenderer.currentEffect();
        if (effect == null || !((GameRendererPostEffectAccessor) gameRenderer).avel$isEffectActive()) return null;
        return ResourceLocation.tryParse(effect.getName());
    }
    //#endif

    private void apply(AppliedPostEffect applied) {
        AvelPostEffect effect = applied.effect();
        boolean needsBelowImage = effect.kind() == AvelPostEffect.Kind.SHADER || needsBlendDraw(effect, applied.weight());
        if (needsBelowImage) this.screenCopy.copyMainTarget();
        boolean hasRendered = switch (effect.kind()) {
            case SHADER -> renderShader(effect);
            case POST_CHAIN -> renderPostChain(applied);
        };
        if (hasRendered) {
            blendWithBelow(effect.blend(), applied.weight());
            this.executed.add(new AvelPostEffectInfo(applied.owner(), effect.id(), effect.kind(), effect.blend(), applied.priority(), applied.weight()));
        }
        this.screenCopy.stopSampling();
    }

    private static boolean needsBlendDraw(AvelPostEffect effect, float weight) {
        return effect.blend() != AvelPostBlend.REPLACE || weight < FULL_WEIGHT;
    }

    private boolean renderShader(AvelPostEffect effect) {
        for (AvelModPass pass : effect.passesBefore()) this.modPasses.runOffscreen(pass);
        AvelModPass shader = effect.shader();
        AvelProgram program = this.modPasses.compiledProgram(shader);
        if (program == null) return false;
        AvelProgram.Variant variant = program.drawVariant(AvelVertexLayouts.fullscreen());
        this.fullscreenPass.renderUnblendedToMainTarget(program, variant, shader.id());
        return true;
    }

    //#if MC >= 26.3
    //$$ private boolean renderPostChain(AppliedPostEffect applied) {
        //$$ String id = applied.effect().id();
        //$$ if (this.reportedPostChains.add(id)) {
            //$$ this.problemReporter.accept("Post effect " + id + " is a vanilla post chain, which this renderer cannot run");
        //$$ }
        //$$ return false;
    //$$ }
    //#else
    private boolean renderPostChain(AppliedPostEffect applied) {
        this.executor.captureHostState(this.hostStateBeforeChain, ChaosGpuHostState.ALL);
        try {
            if (applied.sequence() == VANILLA_SEQUENCE) {
                Minecraft.getInstance().gameRenderer.currentEffect().process(AvelPostChains.frameTime());
                AvelPostHooks.markEntityEffectAppliedByStack();
                return true;
            }
            return this.postChains.process(applied.effect().postChain());
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeChain);
            this.mainTarget.restoreMainTarget();
        }
    }
    //#endif

    private void blendWithBelow(AvelPostBlend blend, float weight) {
        writePostWeight(weight);
        switch (blend) {
            case REPLACE -> {
                if (weight < FULL_WEIGHT) drawBelow(BlendProgram.BELOW_TIMES_REMAINING, this.mixWithBelowState);
            }
            case ADD -> drawBelow(BlendProgram.BELOW_WITH_WEIGHT, this.addEffectToBelowState);
            case MULTIPLY -> {
                drawBelow(BlendProgram.BELOW_TIMES_WEIGHT, this.multiplyEffectByBelowState);
                if (weight < FULL_WEIGHT) drawBelow(BlendProgram.BELOW_TIMES_REMAINING, this.addRemainingBelowState);
            }
        }
    }

    private void writePostWeight(float weight) {
        this.uniformBlocks.frame().scalarAt(POST_WEIGHT, weight);
        this.uniformBlocks.uploadFrameChanges();
    }

    private void drawBelow(BlendProgram blendProgram, ChaosGpuRenderState state) {
        AvelProgram program = blendProgram(blendProgram);
        if (program == null) {
            return;
        }
        AvelProgram.Variant variant = program.drawVariant(AvelVertexLayouts.fullscreen());
        if (!variant.isFailed()) {
            this.fullscreenPass.renderToMainTarget(program, variant, state, BLEND_LABEL);
        }
    }

    private AvelProgram blendProgram(BlendProgram blendProgram) {
        if (!this.library.hasDimension()) {
            return null;
        }
        AvelProgram program = this.blendPrograms.get(blendProgram);
        if (program == null) {
            Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
            stages.put(AvelShaderStage.VERTEX, AvelModPass.DEFAULT_VERTEX);
            stages.put(AvelShaderStage.FRAGMENT, AvelShaderResources.load(blendProgram.shader));
            program = this.library.syntheticProgram(AvelProgramKind.FINAL, stages);
            this.blendPrograms.put(blendProgram, program);
        }
        return program;
    }

    private static ChaosGpuBlend blend(ChaosGpuBlend.Factor sourceColor, ChaosGpuBlend.Factor destinationColor) {
        return new ChaosGpuBlend(sourceColor, destinationColor, ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.ONE);
    }

    private enum BlendProgram {
        BELOW_TIMES_REMAINING(BELOW_TIMES_REMAINING_SHADER),
        BELOW_WITH_WEIGHT(BELOW_WITH_WEIGHT_SHADER),
        BELOW_TIMES_WEIGHT(BELOW_TIMES_WEIGHT_SHADER);

        private final String shader;

        BlendProgram(String shader) {
            this.shader = shader;
        }
    }
}
