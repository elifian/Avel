package dev.elifian.chaoslumen.common.runtime.post;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.post.LumenPostBlend;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffect;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffectInfo;
import dev.elifian.chaoslumen.common.api.post.LumenPostEffects;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.mixin.post.client.GameRendererPostEffectAccessor;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.control.LumenPostEffectsImpl.AppliedPostEffect;
import dev.elifian.chaoslumen.common.runtime.control.LumenPostEffectsImpl;
import dev.elifian.chaoslumen.common.runtime.effect.LumenScreenCopy;
import dev.elifian.chaoslumen.common.runtime.frame.LumenMainTargetRedirect;
import dev.elifian.chaoslumen.common.runtime.pass.LumenFullscreenPass;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassStates;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.program.LumenUniformBlocks;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.world.hook.LumenPostHooks;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

public final class LumenPostStack {
    private static final String BELOW_TIMES_REMAINING_SHADER = "runtime/post/below_weighted_by_remaining.fsh";
    private static final String BELOW_WITH_WEIGHT_SHADER = "runtime/post/below_with_effect_weight.fsh";
    private static final String BELOW_TIMES_WEIGHT_SHADER = "runtime/post/below_scaled_by_weight.fsh";
    private static final String BLEND_LABEL = "lumen post blend";
    private static final String STACK_SCOPE = "post effects";
    private static final int POST_WEIGHT = LumenFrameLayout.offset("lumenPostWeight");
    private static final float FULL_WEIGHT = 1.0f;
    private static final long VANILLA_SEQUENCE = Long.MIN_VALUE;

    private final ChaosGpuRenderState mixWithBelowState = LumenPassStates.overlayState(blend(
            ChaosGpuBlend.Factor.SRC_ALPHA, ChaosGpuBlend.Factor.ONE_MINUS_SRC_ALPHA));
    private final ChaosGpuRenderState addEffectToBelowState = LumenPassStates.overlayState(blend(
            ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.SRC_ALPHA));
    private final ChaosGpuRenderState multiplyEffectByBelowState = LumenPassStates.overlayState(blend(
            ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.SRC_COLOR));
    private final ChaosGpuRenderState addRemainingBelowState = LumenPassStates.overlayState(blend(
            ChaosGpuBlend.Factor.SRC_ALPHA, ChaosGpuBlend.Factor.ONE));
    private final ChaosGpuExecutor executor;
    private final LumenProgramLibrary library;
    private final LumenFullscreenPass fullscreenPass;
    private final LumenModPasses modPasses;
    private final LumenScreenCopy screenCopy;
    private final LumenUniformBlocks uniformBlocks;
    private final LumenMainTargetRedirect mainTarget;
    private final LumenPostEffectsImpl postEffects;
    private final LumenPostChains postChains;
    private final LumenProfiler profiler;
    private final ChaosGpuHostState hostStateBeforeChain = new ChaosGpuHostState();
    private final Map<BlendProgram, LumenProgram> blendPrograms = new EnumMap<>(BlendProgram.class);
    private final List<LumenPostEffectInfo> executed = new ArrayList<>();

    public LumenPostStack(ChaosGpuExecutor executor, LumenProgramLibrary library, LumenFullscreenPass fullscreenPass,
            LumenModPasses modPasses, LumenScreenCopy screenCopy, LumenUniformBlocks uniformBlocks,
            LumenMainTargetRedirect mainTarget, LumenPostEffectsImpl postEffects, LumenPostChains postChains,
            LumenProfiler profiler) {
        this.executor = executor;
        this.library = library;
        this.fullscreenPass = fullscreenPass;
        this.modPasses = modPasses;
        this.screenCopy = screenCopy;
        this.uniformBlocks = uniformBlocks;
        this.mainTarget = mainTarget;
        this.postEffects = postEffects;
        this.postChains = postChains;
        this.profiler = profiler;
    }

    public void applyOverMainTarget() {
        this.executed.clear();
        List<AppliedPostEffect> stack = stackWithVanillaEffect();
        if (!stack.isEmpty()) {
            int stackScope = this.profiler.begin(LumenProfileKind.EXTERNAL, STACK_SCOPE);
            stack.forEach(this::apply);
            writePostWeight(FULL_WEIGHT);
            this.profiler.end(stackScope);
        }
        this.postEffects.recordExecutedStack(this.executed);
    }

    public void close() {
        this.postChains.close();
    }

    private List<AppliedPostEffect> stackWithVanillaEffect() {
        List<AppliedPostEffect> applied = this.postEffects.applied();
        ResourceLocation vanillaEffect = activeVanillaEntityEffect();
        if (vanillaEffect == null) {
            return applied;
        }
        List<AppliedPostEffect> stack = new ArrayList<>(applied.size() + 1);
        AppliedPostEffect vanilla = new AppliedPostEffect(LumenPostEffects.VANILLA_OWNER,
                LumenPostEffect.postChain(LumenPostEffects.VANILLA_ENTITY_EFFECT, vanillaEffect),
                LumenPostEffects.VANILLA_ENTITY_EFFECT_PRIORITY, VANILLA_SEQUENCE, FULL_WEIGHT);
        int insertAt = 0;
        while (insertAt < applied.size()
                && applied.get(insertAt).priority() < LumenPostEffects.VANILLA_ENTITY_EFFECT_PRIORITY) {
            insertAt++;
        }
        stack.addAll(applied);
        stack.add(insertAt, vanilla);
        return stack;
    }

    private static ResourceLocation activeVanillaEntityEffect() {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        PostChain effect = gameRenderer.currentEffect();
        if (effect == null || !((GameRendererPostEffectAccessor) gameRenderer).chaoslumen$isEffectActive()) {
            return null;
        }
        return ResourceLocation.tryParse(effect.getName());
    }

    private void apply(AppliedPostEffect applied) {
        LumenPostEffect effect = applied.effect();
        boolean needsBelowImage = effect.kind() == LumenPostEffect.Kind.SHADER
                || needsBlendDraw(effect, applied.weight());
        if (needsBelowImage) {
            this.screenCopy.copyMainTarget();
        }
        boolean hasRendered = switch (effect.kind()) {
            case SHADER -> renderShader(effect);
            case POST_CHAIN -> renderPostChain(applied);
        };
        if (hasRendered) {
            blendWithBelow(effect.blend(), applied.weight());
            this.executed.add(new LumenPostEffectInfo(applied.owner(), effect.id(), effect.kind(), effect.blend(),
                    applied.priority(), applied.weight()));
        }
        this.screenCopy.stopSampling();
    }

    private static boolean needsBlendDraw(LumenPostEffect effect, float weight) {
        return effect.blend() != LumenPostBlend.REPLACE || weight < FULL_WEIGHT;
    }

    private boolean renderShader(LumenPostEffect effect) {
        for (LumenModPass pass : effect.passesBefore()) {
            this.modPasses.runOffscreen(pass);
        }
        LumenModPass shader = effect.shader();
        LumenProgram program = this.modPasses.compiledProgram(shader);
        if (program == null) {
            return false;
        }
        LumenProgram.Variant variant = program.drawVariant(LumenVertexLayouts.fullscreen());
        this.fullscreenPass.renderUnblendedToMainTarget(program, variant, shader.id());
        return true;
    }

    private boolean renderPostChain(AppliedPostEffect applied) {
        this.executor.captureHostState(this.hostStateBeforeChain, ChaosGpuHostState.ALL);
        try {
            if (applied.sequence() == VANILLA_SEQUENCE) {
                Minecraft.getInstance().gameRenderer.currentEffect().process(LumenPostChains.frameTime());
                LumenPostHooks.markEntityEffectAppliedByStack();
                return true;
            }
            return this.postChains.process(applied.effect().postChain());
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeChain);
            this.mainTarget.restoreMainTarget();
        }
    }

    private void blendWithBelow(LumenPostBlend blend, float weight) {
        writePostWeight(weight);
        switch (blend) {
            case REPLACE -> {
                if (weight < FULL_WEIGHT) {
                    drawBelow(BlendProgram.BELOW_TIMES_REMAINING, this.mixWithBelowState);
                }
            }
            case ADD -> drawBelow(BlendProgram.BELOW_WITH_WEIGHT, this.addEffectToBelowState);
            case MULTIPLY -> {
                drawBelow(BlendProgram.BELOW_TIMES_WEIGHT, this.multiplyEffectByBelowState);
                if (weight < FULL_WEIGHT) {
                    drawBelow(BlendProgram.BELOW_TIMES_REMAINING, this.addRemainingBelowState);
                }
            }
        }
    }

    private void writePostWeight(float weight) {
        this.uniformBlocks.frame().scalarAt(POST_WEIGHT, weight);
        this.uniformBlocks.uploadFrameChanges();
    }

    private void drawBelow(BlendProgram blendProgram, ChaosGpuRenderState state) {
        LumenProgram program = blendProgram(blendProgram);
        if (program == null) {
            return;
        }
        LumenProgram.Variant variant = program.drawVariant(LumenVertexLayouts.fullscreen());
        if (!variant.isFailed()) {
            this.fullscreenPass.renderToMainTarget(program, variant, state, BLEND_LABEL);
        }
    }

    private LumenProgram blendProgram(BlendProgram blendProgram) {
        if (!this.library.hasDimension()) {
            return null;
        }
        LumenProgram program = this.blendPrograms.get(blendProgram);
        if (program == null) {
            Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
            stages.put(LumenShaderStage.VERTEX, LumenModPass.DEFAULT_VERTEX);
            stages.put(LumenShaderStage.FRAGMENT, LumenShaderResources.load(blendProgram.shader));
            program = this.library.syntheticProgram(LumenProgramKind.FINAL, stages);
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
