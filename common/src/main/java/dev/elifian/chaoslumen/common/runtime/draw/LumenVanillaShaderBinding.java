package dev.elifian.chaoslumen.common.runtime.draw;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.shader.LumenModProgram;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenAlphaTest;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenParticleOrdering;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenFamilyInjections;
import dev.elifian.chaoslumen.common.runtime.draw.LumenVanillaShader.Draw;
import dev.elifian.chaoslumen.common.runtime.draw.LumenVanillaShader.DrawPass;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSkyOverride;
import dev.elifian.chaoslumen.common.runtime.frame.LumenFrameState;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenVanillaShaderMap;
import dev.elifian.chaoslumen.common.runtime.pack.LumenShaderWarmup;
import dev.elifian.chaoslumen.common.runtime.pass.LumenRenderStage;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import dev.elifian.chaoslumen.common.world.terrain.LumenVanillaBlockVertex;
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

public final class LumenVanillaShaderBinding {
    private static final String LAYOUT_NAME_SEPARATOR = "_";
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final String POSITION_ATTRIBUTE = "Position";
    private static final char NAMESPACE_SEPARATOR = ':';
    private static final int DRAW_HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT;
    private static final Set<LumenWorldPhase> GBUFFERS_PHASES = gbuffersPhases();
    private static final Set<LumenWorldPhase> SHADOW_PHASES = EnumSet.of(LumenWorldPhase.TERRAIN_OPAQUE,
            LumenWorldPhase.ENTITIES, LumenWorldPhase.BLOCK_ENTITIES, LumenWorldPhase.TERRAIN_TRANSLUCENT);

    private final ChaosGpuExecutor executor;
    private final LumenProgramLibrary library;
    private final LumenFrameState frameState;
    private final LumenDrawUniforms drawUniforms;
    private final LumenGbufferBinding gbufferBinding;
    private final LumenSkyOverride skyOverride;
    private final LumenFamilyInjections familyInjections;
    private final Supplier<List<LumenProgramProvider>> programProviders;
    private final Runnable bindMaterialIds;
    private final Consumer<String> problemReporter;
    private final boolean doesBeaconBeamWriteDepth;
    private final Map<VertexFormat, LumenVertexLayout> layoutsByFormat = new IdentityHashMap<>();
    private final Map<ShaderInstance, Map<LumenProgramFamily, LumenVanillaShader>> forcedShaders =
            new IdentityHashMap<>();
    private final ChaosGpuHostState hostStateBeforeDraw = new ChaosGpuHostState();
    private final LumenParticleDraws particleDraws;
    private ChaosGpuRenderPass boundPass;
    private boolean isBoundForPlainBlock;
    private VertexFormat boundShaderFormat;
    private LumenProgramFamily forcedFamily;

    public LumenVanillaShaderBinding(ChaosGpuExecutor executor, LumenProgramLibrary library, LumenFrameState frameState,
            LumenDrawUniforms drawUniforms, LumenGbufferBinding gbufferBinding, LumenSkyOverride skyOverride,
            LumenFamilyInjections familyInjections, Supplier<List<LumenProgramProvider>> programProviders,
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
        this.particleDraws = new LumenParticleDraws(programProviders);
    }

    public boolean canTakeOverDraws() {
        return !this.skyOverride.isBound() && this.frameState.isFrameActive() && this.boundPass == null
                && this.frameState.isDrawingGeometry();
    }

    public boolean apply(ShaderInstance shader) {
        LumenProgramFamily family = this.forcedFamily != null ? this.forcedFamily
                : this.particleDraws.familyFor(shader);
        LumenVanillaShader vanillaShader = family == null ? cachedShader(shader) : cachedForcedShader(shader, family);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) {
            return false;
        }
        LumenProgram program = draw.program();
        boolean isPlainBlock = drawsPlainBlock(shader, LumenShaderHooks.boundVertexFormat());
        LumenVertexLayout layout = isPlainBlock ? layoutForExact(DefaultVertexFormat.BLOCK) : vanillaShader.layout();
        LumenProgram.Variant variant = program.drawVariant(layout, draw.alphaTest().canDiscard());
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
            List<LumenShaderInjection> injections) {
        return bindChaosGeometry(pass, shader, injections, LumenVertexLayouts.chaosEngine());
    }

    public ChaosGpuPipeline bindEffect(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<LumenShaderInjection> injections) {
        return bindChaosGeometry(pass, shader, injections, cachedShader(shader).layout());
    }

    private ChaosGpuPipeline bindChaosGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<LumenShaderInjection> injections, LumenVertexLayout layout) {
        LumenVanillaShader vanillaShader = cachedShader(shader);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) {
            return null;
        }
        LumenProgram program = injections.isEmpty() ? draw.program()
                : this.library.program(draw.kind(), withInjections(draw.program().injections(), injections));
        if (program == null) {
            return null;
        }
        LumenProgram.Variant variant = program.drawVariant(layout, draw.alphaTest().canDiscard());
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
        return drawFormat == DefaultVertexFormat.BLOCK || LumenVanillaBlockVertex.isExtended(drawFormat);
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

    public void forceFamily(LumenProgramFamily family) {
        this.forcedFamily = family;
    }

    public void collectDrawCompilations(Collection<ShaderInstance> shaders, LumenShaderWarmup.Builder warmup) {
        for (ShaderInstance shader : shaders) {
            LumenVanillaShader vanillaShader = cachedShader(shader);
            for (LumenWorldPhase phase : GBUFFERS_PHASES) {
                collectDrawCompilation(shader, vanillaShader, phase, gbuffersDrawPass(phase), warmup);
            }
            for (LumenWorldPhase phase : SHADOW_PHASES) {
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

    private boolean bindDraw(ChaosGpuRenderPass pass, ShaderInstance shader, LumenVanillaShader vanillaShader,
            Draw draw, LumenProgram.Variant variant) {
        LumenProgram program = draw.program();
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
            ChaosLumen.LOGGER.debug("Cannot bind {}", program.stem(), exception);
            this.problemReporter.accept("Cannot bind " + program.stem() + ": " + exception);
            return false;
        } finally {
            this.frameState.setBindingVanillaShader(false);
        }
    }

    private void writeDrawUniforms(ShaderInstance shader, LumenVanillaShader vanillaShader, Draw draw) {
        this.frameState.setVanillaShaderTextured(vanillaShader.layout().attributes().contains(UV0_ATTRIBUTE));
        this.drawUniforms.writeVanillaShaderUniforms(shader);
        this.bindMaterialIds.run();
        this.drawUniforms.writeAlphaTest(draw.alphaTest());
        this.drawUniforms.writeVanillaDrawRenderStage(vanillaShader.renderStage(this.drawUniforms.renderStage()));
        this.particleDraws.writeDrawState(this.drawUniforms);
    }

    private boolean shouldBeaconBeamWriteDepth(LumenProgramKind kind) {
        return this.doesBeaconBeamWriteDepth && kind == LumenProgramKind.GBUFFERS_BEACONBEAM
                && !this.frameState.isShadowPass();
    }

    private void restoreStateAfterDraw() {
        this.executor.restoreHostState(this.hostStateBeforeDraw);
        this.gbufferBinding.unbindDraw();
        this.particleDraws.resetDrawState(this.drawUniforms);
        this.drawUniforms.writeBufferMotion(null);
    }

    private LumenVanillaShader cachedShader(ShaderInstance shader) {
        LumenVanillaShader.Holder holder = (LumenVanillaShader.Holder) shader;
        LumenVanillaShader cached = holder.chaoslumen$vanillaShader();
        LumenDimension dimension = this.library.dimension();
        if (cached == null || !cached.isCurrentFor(this, dimension)) {
            cached = new LumenVanillaShader(this, dimension, providedFamily(shader), modProgram(shader),
                    shaderInjections(shader),
                    LumenRenderStage.forVanillaShader(shader.getName(), LumenVanillaShader.PHASE_RENDER_STAGE),
                    layoutFor(shader.getVertexFormat()));
            holder.chaoslumen$setVanillaShader(cached);
        }
        return cached;
    }

    private LumenVanillaShader cachedForcedShader(ShaderInstance shader, LumenProgramFamily family) {
        Map<LumenProgramFamily, LumenVanillaShader> byFamily =
                this.forcedShaders.computeIfAbsent(shader, key -> new EnumMap<>(LumenProgramFamily.class));
        LumenVanillaShader cached = byFamily.get(family);
        LumenDimension dimension = this.library.dimension();
        if (cached == null || !cached.isCurrentFor(this, dimension)) {
            cached = new LumenVanillaShader(this, dimension, family, null, shaderInjections(shader),
                    LumenRenderStage.forVanillaShader(shader.getName(), LumenVanillaShader.PHASE_RENDER_STAGE),
                    layoutFor(shader.getVertexFormat()));
            byFamily.put(family, cached);
        }
        return cached;
    }

    private Draw drawFor(ShaderInstance shader, LumenVanillaShader vanillaShader) {
        LumenWorldPhase phase = this.frameState.geometryPhase();
        if (phase == null) {
            return Draw.KEEP_VANILLA;
        }
        return cachedDraw(shader, vanillaShader, phase, drawPass());
    }

    private Draw cachedDraw(ShaderInstance shader, LumenVanillaShader vanillaShader, LumenWorldPhase phase,
            DrawPass drawPass) {
        Draw draw = vanillaShader.draw(phase, drawPass, this.familyInjections.selectionVersion());
        if (draw == null) {
            draw = resolveDraw(shader, vanillaShader, phase, drawPass);
            vanillaShader.rememberDraw(phase, drawPass, draw);
        }
        return draw;
    }

    private void collectDrawCompilation(ShaderInstance shader, LumenVanillaShader vanillaShader, LumenWorldPhase phase,
            DrawPass drawPass, LumenShaderWarmup.Builder warmup) {
        Draw draw = cachedDraw(shader, vanillaShader, phase, drawPass);
        if (draw.keepsVanilla()) {
            return;
        }
        LumenProgramFamily family = LumenVanillaShaderMap.family(requestedKind(shader, vanillaShader, phase, drawPass));
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        boolean isAlphaTested = draw.alphaTest().canDiscard();
        for (List<LumenShaderInjection> familyInjected : this.familyInjections.selections(family, isShadowPass)) {
            LumenProgram program = this.library.program(draw.kind(),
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
                && this.library.particleOrdering() == LumenParticleOrdering.MIXED;
        return areParticlesTranslucent ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private DrawPass gbuffersDrawPass(LumenWorldPhase phase) {
        boolean isAfterDeferred = phase.ordinal() > LumenWorldPhase.DEFERRED.ordinal();
        boolean areParticlesTranslucent = isAfterDeferred
                && this.library.particleOrdering() == LumenParticleOrdering.MIXED;
        return areParticlesTranslucent ? DrawPass.GBUFFERS_AFTER_DEFERRED : DrawPass.GBUFFERS;
    }

    private static Set<LumenWorldPhase> gbuffersPhases() {
        Set<LumenWorldPhase> phases = EnumSet.range(LumenWorldPhase.SKY, LumenWorldPhase.HAND_TRANSLUCENT);
        phases.remove(LumenWorldPhase.DEFERRED);
        return phases;
    }

    private Draw resolveDraw(ShaderInstance shader, LumenVanillaShader vanillaShader, LumenWorldPhase phase,
            DrawPass drawPass) {
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        LumenProgramKind requestedKind = requestedKind(shader, vanillaShader, phase, drawPass);
        LumenProgramKind kind = requestedKind;
        if (kind != null && isShadowPass) {
            kind = LumenVanillaShaderMap.shadowKind(kind);
        }
        if (kind == null || this.library.resolve(kind) == null) {
            return Draw.KEEP_VANILLA;
        }
        LumenProgramFamily family = LumenVanillaShaderMap.family(requestedKind);
        List<LumenShaderInjection> familyInjected = this.familyInjections.get(family, isShadowPass);
        List<LumenShaderInjection> injections = withShaderInjections(vanillaShader, familyInjected);
        LumenModProgram modProgram = vanillaShader.modProgram();
        LumenProgram program = modProgram == null || isShadowPass ? null
                : this.library.packAddonProgram(modProgram.stem(), injections);
        if (program == null) {
            program = this.library.program(kind, injections);
        }
        if (program == null) {
            return Draw.KEEP_VANILLA;
        }
        LumenAlphaTest alphaTest = program.alphaTest();
        if (alphaTest == null) {
            alphaTest = LumenVanillaShaderMap.alphaTest(shader.getName(), phase, isShadowPass);
        }
        boolean writesShadowDepth = isShadowPass && vanillaShader.providedFamily() == null
                && LumenVanillaShaderMap.kind(shader.getName(), phase) == null;
        return new Draw(kind, program, alphaTest, writesShadowDepth);
    }

    private LumenProgramKind requestedKind(ShaderInstance shader, LumenVanillaShader vanillaShader,
            LumenWorldPhase phase, DrawPass drawPass) {
        LumenProgramFamily family = vanillaShader.providedFamily();
        LumenProgramKind kind = family != null
                ? LumenVanillaShaderMap.kind(family, phase)
                : LumenVanillaShaderMap.kind(shader.getName(), phase);
        if (kind == null && drawPass == DrawPass.SHADOW && castsModShadow(shader, vanillaShader, phase)) {
            return LumenProgramKind.GBUFFERS_ENTITIES;
        }
        boolean isParticleDrawAfterDeferred = kind == LumenProgramKind.GBUFFERS_PARTICLES
                && drawPass == DrawPass.GBUFFERS_AFTER_DEFERRED;
        return isParticleDrawAfterDeferred ? LumenProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT : kind;
    }

    private static boolean castsModShadow(ShaderInstance shader, LumenVanillaShader vanillaShader,
            LumenWorldPhase phase) {
        boolean isEntityPhase = phase == LumenWorldPhase.ENTITIES || phase == LumenWorldPhase.BLOCK_ENTITIES;
        List<String> attributes = vanillaShader.layout().attributes();
        return isEntityPhase && shader.getName().indexOf(NAMESPACE_SEPARATOR) >= 0
                && attributes.contains(POSITION_ATTRIBUTE) && attributes.contains(UV0_ATTRIBUTE);
    }

    private static List<LumenShaderInjection> withShaderInjections(LumenVanillaShader vanillaShader,
            List<LumenShaderInjection> familyInjected) {
        return withInjections(vanillaShader.shaderInjections(), familyInjected);
    }

    private static List<LumenShaderInjection> withInjections(List<LumenShaderInjection> first,
            List<LumenShaderInjection> second) {
        if (first.isEmpty()) {
            return second;
        }
        List<LumenShaderInjection> combined = new ArrayList<>(first);
        combined.addAll(second);
        return combined;
    }

    private LumenProgramFamily providedFamily(ShaderInstance shader) {
        for (LumenProgramProvider provider : this.programProviders.get()) {
            LumenProgramFamily family = provider.familyFor(shader);
            if (family != null) {
                return family;
            }
        }
        return null;
    }

    private LumenModProgram modProgram(ShaderInstance shader) {
        for (LumenProgramProvider provider : this.programProviders.get()) {
            LumenModProgram program = provider.programFor(shader);
            if (program != null) {
                return program;
            }
        }
        return null;
    }

    private List<LumenShaderInjection> shaderInjections(ShaderInstance shader) {
        List<LumenShaderInjection> injections = new ArrayList<>(0);
        for (LumenProgramProvider provider : this.programProviders.get()) {
            LumenShaderInjection injection = provider.injection(shader);
            if (injection != null && !injection.isEmpty()) {
                injections.add(injection);
            }
        }
        return List.copyOf(injections);
    }

    private LumenVertexLayout layoutFor(VertexFormat shaderFormat) {
        return layoutForExact(LumenVanillaBlockVertex.extendedFormat(shaderFormat));
    }

    private LumenVertexLayout layoutForExact(VertexFormat format) {
        LumenVertexLayout layout = this.layoutsByFormat.get(format);
        if (layout == null) {
            List<String> attributes = format.getElementAttributeNames();
            layout = LumenVertexLayouts.vanilla(String.join(LAYOUT_NAME_SEPARATOR, attributes), attributes);
            this.layoutsByFormat.put(format, layout);
        }
        return layout;
    }
}
