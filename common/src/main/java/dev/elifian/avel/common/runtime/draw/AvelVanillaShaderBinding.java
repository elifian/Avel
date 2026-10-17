package dev.elifian.avel.common.runtime.draw;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelModProgram;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.directive.AvelAlphaTest;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.Draw;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.DrawPass;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import dev.elifian.avel.common.world.terrain.AvelVanillaBlockVertex;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderInstance;

public final class AvelVanillaShaderBinding {
    private static final String LAYOUT_NAME_SEPARATOR = "_";
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final String POSITION_ATTRIBUTE = "Position";
    private static final char NAMESPACE_SEPARATOR = ':';
    private static final int DRAW_HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT;
    private static final Set<AvelWorldPhase> GBUFFERS_PHASES = gbuffersPhases();
    private static final Set<AvelWorldPhase> SHADOW_PHASES = EnumSet.of(AvelWorldPhase.TERRAIN_OPAQUE,
            AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.TERRAIN_TRANSLUCENT);

    private final ChaosGpuExecutor executor;
    private final AvelProgramLibrary library;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelGbufferBinding gbufferBinding;
    private final AvelSkyOverride skyOverride;
    private final AvelFamilyInjections familyInjections;
    private final Supplier<List<AvelProgramProvider>> programProviders;
    private final Runnable bindMaterialIds;
    private final Consumer<String> problemReporter;
    private final boolean doesBeaconBeamWriteDepth;
    private final Map<VertexFormat, AvelVertexLayout> layoutsByFormat = new IdentityHashMap<>();
    private final Map<ShaderInstance, Map<AvelProgramFamily, AvelVanillaShader>> forcedShaders =
            new IdentityHashMap<>();
    private final ChaosGpuHostState hostStateBeforeDraw = new ChaosGpuHostState();
    private final AvelParticleDraws particleDraws;
    private ChaosGpuRenderPass boundPass;
    private boolean isBoundForPlainBlock;
    private VertexFormat boundShaderFormat;
    private AvelProgramFamily forcedFamily;

    public AvelVanillaShaderBinding(ChaosGpuExecutor executor, AvelProgramLibrary library, AvelFrameState frameState,
            AvelDrawUniforms drawUniforms, AvelGbufferBinding gbufferBinding, AvelSkyOverride skyOverride,
            AvelFamilyInjections familyInjections, Supplier<List<AvelProgramProvider>> programProviders,
            Runnable bindMaterialIds, Consumer<String> problemReporter, boolean doesBeaconBeamWriteDepth) {
        this.executor = executor;
        this.library = library;
        this.frameState = frameState;
        this.drawUniforms = drawUniforms;
        this.gbufferBinding = gbufferBinding;
        this.skyOverride = skyOverride;
        this.familyInjections = familyInjections;
        this.programProviders = programProviders;
        this.bindMaterialIds = bindMaterialIds;
        this.problemReporter = problemReporter;
        this.doesBeaconBeamWriteDepth = doesBeaconBeamWriteDepth;
        this.particleDraws = new AvelParticleDraws(programProviders);
    }

    public boolean canTakeOverDraws() {
        return !this.skyOverride.isBound() && this.frameState.isFrameActive() && this.boundPass == null
                && this.frameState.isDrawingGeometry();
    }

    public boolean apply(ShaderInstance shader) {
        AvelProgramFamily family = this.forcedFamily != null ? this.forcedFamily
                : this.particleDraws.familyFor(shader);
        AvelVanillaShader vanillaShader = family == null ? cachedShader(shader) : cachedForcedShader(shader, family);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) {
            return false;
        }
        AvelProgram program = draw.program();
        boolean isPlainBlock = drawsPlainBlock(shader, AvelShaderHooks.boundVertexFormat());
        AvelVertexLayout layout = isPlainBlock ? layoutForExact(DefaultVertexFormat.BLOCK) : vanillaShader.layout();
        AvelProgram.Variant variant = program.drawVariant(layout, draw.alphaTest().canDiscard());
        if (variant.isFailed()) {
            return false;
        }
        this.executor.captureHostState(this.hostStateBeforeDraw, DRAW_HOST_STATE);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(program.stem());
        pass.retainRenderTarget();
        if (!bindDraw(pass, shader, vanillaShader, draw, variant)) {
            return false;
        }
        this.boundPass = pass;
        this.isBoundForPlainBlock = isPlainBlock;
        return true;
    }

    public ChaosGpuPipeline bindRetained(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<AvelShaderInjection> injections) {
        return bindChaosGeometry(pass, shader, injections, AvelVertexLayouts.chaosEngine());
    }

    public ChaosGpuPipeline bindEffect(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<AvelShaderInjection> injections) {
        return bindChaosGeometry(pass, shader, injections, cachedShader(shader).layout());
    }

    private ChaosGpuPipeline bindChaosGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<AvelShaderInjection> injections, AvelVertexLayout layout) {
        AvelVanillaShader vanillaShader = cachedShader(shader);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) {
            return null;
        }
        AvelProgram program = injections.isEmpty() ? draw.program()
                : this.library.program(draw.kind(), withInjections(draw.program().injections(), injections));
        if (program == null) {
            return null;
        }
        AvelProgram.Variant variant = program.drawVariant(layout, draw.alphaTest().canDiscard());
        if (variant.isFailed()) {
            return null;
        }
        this.executor.captureHostState(this.hostStateBeforeDraw, DRAW_HOST_STATE);
        this.frameState.setBindingVanillaShader(true);
        try {
            writeDrawUniforms(shader, vanillaShader, draw);
            this.gbufferBinding.bindDraw(pass, program, variant);
            return variant.pipeline();
        } catch (RuntimeException exception) {
            restoreStateAfterDraw();
            this.problemReporter.accept("Cannot bind " + program.stem() + " for ChaosLib: " + exception);
            return null;
        } finally {
            this.frameState.setBindingVanillaShader(false);
        }
    }

    public void releaseRetained() {
        restoreStateAfterDraw();
    }

    public boolean matches(VertexFormat drawFormat) {
        return this.boundPass == null || this.boundShaderFormat != DefaultVertexFormat.BLOCK
                || !isBlockFamily(drawFormat) || drawsPlainBlock(drawFormat) == this.isBoundForPlainBlock;
    }

    private boolean drawsPlainBlock(ShaderInstance shader, VertexFormat drawFormat) {
        this.boundShaderFormat = shader.getVertexFormat();
        return this.boundShaderFormat == DefaultVertexFormat.BLOCK && drawsPlainBlock(drawFormat);
    }

    private static boolean drawsPlainBlock(VertexFormat drawFormat) {
        return drawFormat == DefaultVertexFormat.BLOCK;
    }

    private static boolean isBlockFamily(VertexFormat drawFormat) {
        return drawFormat == DefaultVertexFormat.BLOCK || AvelVanillaBlockVertex.isExtended(drawFormat);
    }

    public void release() {
        ChaosGpuRenderPass pass = this.boundPass;
        if (pass == null) {
            return;
        }
        this.boundPass = null;
        try {
            pass.close();
        } finally {
            restoreStateAfterDraw();
        }
    }

    public void forceFamily(AvelProgramFamily family) {
        this.forcedFamily = family;
    }

    public void collectDrawCompilations(Collection<ShaderInstance> shaders, AvelShaderWarmup.Builder warmup) {
        for (ShaderInstance shader : shaders) {
            AvelVanillaShader vanillaShader = cachedShader(shader);
            for (AvelWorldPhase phase : GBUFFERS_PHASES) {
                collectDrawCompilation(shader, vanillaShader, phase, gbuffersDrawPass(phase), warmup);
            }
            for (AvelWorldPhase phase : SHADOW_PHASES) {
                collectDrawCompilation(shader, vanillaShader, phase, DrawPass.SHADOW, warmup);
            }
        }
    }

    public boolean interceptUniform(Uniform uniform) {
        if (this.boundPass == null) {
            return false;
        }
        this.drawUniforms.captureVanillaUniform(uniform);
        return true;
    }

    private boolean bindDraw(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVanillaShader vanillaShader,
            Draw draw, AvelProgram.Variant variant) {
        AvelProgram program = draw.program();
        this.frameState.setBindingVanillaShader(true);
        try {
            writeDrawUniforms(shader, vanillaShader, draw);
            this.gbufferBinding.bindDraw(pass, program, variant);
            if (shouldBeaconBeamWriteDepth(draw.kind()) || draw.writesShadowDepth()) {
                RenderSystem.depthMask(true);
            }
            return true;
        } catch (RuntimeException exception) {
            pass.close();
            restoreStateAfterDraw();
            Avel.LOGGER.debug("Cannot bind {}", program.stem(), exception);
            this.problemReporter.accept("Cannot bind " + program.stem() + ": " + exception);
            return false;
        } finally {
            this.frameState.setBindingVanillaShader(false);
        }
    }

    private void writeDrawUniforms(ShaderInstance shader, AvelVanillaShader vanillaShader, Draw draw) {
        this.frameState.setVanillaShaderTextured(vanillaShader.layout().attributes().contains(UV0_ATTRIBUTE));
        this.drawUniforms.writeVanillaShaderUniforms(shader);
        this.bindMaterialIds.run();
        this.drawUniforms.writeAlphaTest(draw.alphaTest());
        this.drawUniforms.writeVanillaDrawRenderStage(vanillaShader.renderStage(this.drawUniforms.renderStage()));
        this.particleDraws.writeDrawState(this.drawUniforms);
    }

    private boolean shouldBeaconBeamWriteDepth(AvelProgramKind kind) {
        return this.doesBeaconBeamWriteDepth && kind == AvelProgramKind.GBUFFERS_BEACONBEAM
                && !this.frameState.isShadowPass();
    }

    private void restoreStateAfterDraw() {
        this.executor.restoreHostState(this.hostStateBeforeDraw);
        this.gbufferBinding.unbindDraw();
        this.particleDraws.resetDrawState(this.drawUniforms);
        this.drawUniforms.writeBufferMotion(null);
    }

    private AvelVanillaShader cachedShader(ShaderInstance shader) {
        AvelVanillaShader.Holder holder = (AvelVanillaShader.Holder) shader;
        AvelVanillaShader cached = holder.avel$vanillaShader();
        AvelDimension dimension = this.library.dimension();
        if (cached == null || !cached.isCurrentFor(this, dimension)) {
            cached = new AvelVanillaShader(this, dimension, providedFamily(shader), modProgram(shader),
                    shaderInjections(shader),
                    AvelRenderStage.forVanillaShader(shader.getName(), AvelVanillaShader.PHASE_RENDER_STAGE),
                    layoutFor(shader.getVertexFormat()));
            holder.avel$setVanillaShader(cached);
        }
        return cached;
    }

    private AvelVanillaShader cachedForcedShader(ShaderInstance shader, AvelProgramFamily family) {
        Map<AvelProgramFamily, AvelVanillaShader> byFamily =
                this.forcedShaders.computeIfAbsent(shader, key -> new EnumMap<>(AvelProgramFamily.class));
        AvelVanillaShader cached = byFamily.get(family);
        AvelDimension dimension = this.library.dimension();
        if (cached == null || !cached.isCurrentFor(this, dimension)) {
            cached = new AvelVanillaShader(this, dimension, family, null, shaderInjections(shader),
                    AvelRenderStage.forVanillaShader(shader.getName(), AvelVanillaShader.PHASE_RENDER_STAGE),
                    layoutFor(shader.getVertexFormat()));
            byFamily.put(family, cached);
        }
        return cached;
    }

    private Draw drawFor(ShaderInstance shader, AvelVanillaShader vanillaShader) {
        AvelWorldPhase phase = this.frameState.geometryPhase();
        if (phase == null) {
            return Draw.KEEP_VANILLA;
        }
        return cachedDraw(shader, vanillaShader, phase, drawPass());
    }

    private Draw cachedDraw(ShaderInstance shader, AvelVanillaShader vanillaShader, AvelWorldPhase phase,
            DrawPass drawPass) {
        Draw draw = vanillaShader.draw(phase, drawPass, this.familyInjections.selectionVersion());
        if (draw == null) {
            draw = resolveDraw(shader, vanillaShader, phase, drawPass);
            vanillaShader.rememberDraw(phase, drawPass, draw);
        }
        return draw;
    }

    private void collectDrawCompilation(ShaderInstance shader, AvelVanillaShader vanillaShader, AvelWorldPhase phase,
            DrawPass drawPass, AvelShaderWarmup.Builder warmup) {
        Draw draw = cachedDraw(shader, vanillaShader, phase, drawPass);
        if (draw.keepsVanilla()) {
            return;
        }
        AvelProgramFamily family = AvelVanillaShaderMap.family(requestedKind(shader, vanillaShader, phase, drawPass));
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        boolean isAlphaTested = draw.alphaTest().canDiscard();
        for (List<AvelShaderInjection> familyInjected : this.familyInjections.selections(family, isShadowPass)) {
            AvelProgram program = this.library.program(draw.kind(),
                    withShaderInjections(vanillaShader, familyInjected));
            if (program != null) {
                warmup.addDraw(program, vanillaShader.layout(), isAlphaTested);
            }
        }
    }

    private DrawPass drawPass() {
        if (this.frameState.isShadowPass()) {
            return DrawPass.SHADOW;
        }
        boolean areParticlesTranslucent = this.frameState.haveDeferredPassesRun()
                && this.library.particleOrdering() == AvelParticleOrdering.MIXED;
        return areParticlesTranslucent ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private DrawPass gbuffersDrawPass(AvelWorldPhase phase) {
        boolean isAfterDeferred = phase.ordinal() > AvelWorldPhase.DEFERRED.ordinal();
        boolean areParticlesTranslucent = isAfterDeferred
                && this.library.particleOrdering() == AvelParticleOrdering.MIXED;
        return areParticlesTranslucent ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private static Set<AvelWorldPhase> gbuffersPhases() {
        Set<AvelWorldPhase> phases = EnumSet.range(AvelWorldPhase.SKY, AvelWorldPhase.HAND_TRANSLUCENT);
        phases.remove(AvelWorldPhase.DEFERRED);
        return phases;
    }

    private Draw resolveDraw(ShaderInstance shader, AvelVanillaShader vanillaShader, AvelWorldPhase phase,
            DrawPass drawPass) {
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        AvelProgramKind requestedKind = requestedKind(shader, vanillaShader, phase, drawPass);
        AvelProgramKind kind = requestedKind;
        if (kind != null && isShadowPass) {
            kind = AvelVanillaShaderMap.shadowKind(kind);
        }
        if (kind == null || this.library.resolve(kind) == null) {
            return Draw.KEEP_VANILLA;
        }
        AvelProgramFamily family = AvelVanillaShaderMap.family(requestedKind);
        List<AvelShaderInjection> familyInjected = this.familyInjections.get(family, isShadowPass);
        List<AvelShaderInjection> injections = withShaderInjections(vanillaShader, familyInjected);
        AvelModProgram modProgram = vanillaShader.modProgram();
        AvelProgram program = modProgram == null || isShadowPass ? null
                : this.library.packAddonProgram(modProgram.stem(), injections);
        if (program == null) {
            program = this.library.program(kind, injections);
        }
        if (program == null) {
            return Draw.KEEP_VANILLA;
        }
        AvelAlphaTest alphaTest = program.alphaTest();
        if (alphaTest == null) {
            alphaTest = AvelVanillaShaderMap.alphaTest(shader.getName(), phase, isShadowPass);
        }
        boolean writesShadowDepth = isShadowPass && vanillaShader.providedFamily() == null
                && AvelVanillaShaderMap.kind(shader.getName(), phase) == null;
        return new Draw(kind, program, alphaTest, writesShadowDepth);
    }

    private AvelProgramKind requestedKind(ShaderInstance shader, AvelVanillaShader vanillaShader,
            AvelWorldPhase phase, DrawPass drawPass) {
        AvelProgramFamily family = vanillaShader.providedFamily();
        AvelProgramKind kind = family != null
                ? AvelVanillaShaderMap.kind(family, phase)
                : AvelVanillaShaderMap.kind(shader.getName(), phase);
        if (kind == null && drawPass == DrawPass.SHADOW && castsModShadow(shader, vanillaShader, phase)) {
            return AvelProgramKind.GBUFFERS_ENTITIES;
        }
        boolean isParticleDrawAfterDeferred = kind == AvelProgramKind.GBUFFERS_PARTICLES
                && drawPass == DrawPass.GBUFFERS_AFTER_DEFERRED;
        return isParticleDrawAfterDeferred ? AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT : kind;
    }

    private static boolean castsModShadow(ShaderInstance shader, AvelVanillaShader vanillaShader,
            AvelWorldPhase phase) {
        boolean isEntityPhase = phase == AvelWorldPhase.ENTITIES || phase == AvelWorldPhase.BLOCK_ENTITIES;
        List<String> attributes = vanillaShader.layout().attributes();
        return isEntityPhase && shader.getName().indexOf(NAMESPACE_SEPARATOR) >= 0
                && attributes.contains(POSITION_ATTRIBUTE) && attributes.contains(UV0_ATTRIBUTE);
    }

    private static List<AvelShaderInjection> withShaderInjections(AvelVanillaShader vanillaShader,
            List<AvelShaderInjection> familyInjected) {
        return withInjections(vanillaShader.shaderInjections(), familyInjected);
    }

    private static List<AvelShaderInjection> withInjections(List<AvelShaderInjection> first,
            List<AvelShaderInjection> second) {
        if (first.isEmpty()) {
            return second;
        }
        List<AvelShaderInjection> combined = new ArrayList<>(first);
        combined.addAll(second);
        return combined;
    }

    private AvelProgramFamily providedFamily(ShaderInstance shader) {
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelProgramFamily family = provider.familyFor(shader);
            if (family != null) {
                return family;
            }
        }
        return null;
    }

    private AvelModProgram modProgram(ShaderInstance shader) {
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelModProgram program = provider.programFor(shader);
            if (program != null) {
                return program;
            }
        }
        return null;
    }

    private List<AvelShaderInjection> shaderInjections(ShaderInstance shader) {
        List<AvelShaderInjection> injections = new ArrayList<>(0);
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelShaderInjection injection = provider.injection(shader);
            if (injection != null && !injection.isEmpty()) {
                injections.add(injection);
            }
        }
        return List.copyOf(injections);
    }

    private AvelVertexLayout layoutFor(VertexFormat shaderFormat) {
        return layoutForExact(AvelVanillaBlockVertex.extendedFormat(shaderFormat));
    }

    private AvelVertexLayout layoutForExact(VertexFormat format) {
        AvelVertexLayout layout = this.layoutsByFormat.get(format);
        if (layout == null) {
            List<String> attributes = format.getElementAttributeNames();
            layout = AvelVertexLayouts.vanilla(String.join(LAYOUT_NAME_SEPARATOR, attributes), attributes);
            this.layoutsByFormat.put(format, layout);
        }
        return layout;
    }
}
