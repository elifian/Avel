//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.draw;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelModProgram;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.avsl.compile.AvslCoreShader;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.Draw;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pass.AvelRenderStage;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import dev.elifian.avel.common.world.terrain.AvelVanillaBlockVertex;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderInstance;

public final class AvelVanillaShaderBinding {
    private static final String LAYOUT_NAME_SEPARATOR = "_";
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final int DRAW_HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT;

    private final ChaosGpuExecutor executor;
    private final AvelProgramLibrary library;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelVanillaDraws draws;
    private final AvelGbufferBinding gbufferBinding;
    private final AvelSkyOverride skyOverride;
    private final AvelFamilyInjections familyInjections;
    private final Supplier<List<AvelProgramProvider>> programProviders;
    private final Runnable bindMaterialIds;
    private final Consumer<String> problemReporter;
    private final boolean doesBeaconBeamWriteDepth;
    private final Map<VertexFormat, AvelVertexLayout> layoutsByFormat = new IdentityHashMap<>();
    private final Map<ShaderInstance, Map<AvelProgramFamily, AvelVanillaShader>> forcedShaders = new IdentityHashMap<>();
    private final ChaosGpuHostState hostStateBeforeDraw = new ChaosGpuHostState();
    private final AvelParticleDraws particleDraws;
    private ChaosGpuRenderPass boundPass;
    private boolean isBoundForPlainBlock;
    private VertexFormat boundShaderFormat;
    private AvelProgramFamily forcedFamily;

    public AvelVanillaShaderBinding(ChaosGpuExecutor executor, AvelProgramLibrary library, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelGbufferBinding gbufferBinding, AvelSkyOverride skyOverride, AvelFamilyInjections familyInjections, Supplier<List<AvelProgramProvider>> programProviders, Runnable bindMaterialIds, Consumer<String> problemReporter, boolean doesBeaconBeamWriteDepth) {
        this.executor = executor;
        this.library = library;
        this.frameState = frameState;
        this.draws = new AvelVanillaDraws(library, frameState, familyInjections);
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
        return !this.skyOverride.isBound() && this.frameState.isFrameActive() && this.boundPass == null && this.frameState.isDrawingGeometry();
    }

    public boolean apply(ShaderInstance shader) {
        AvelProgramFamily family = this.forcedFamily != null ? this.forcedFamily : this.particleDraws.familyFor(shader);
        AvelVanillaShader vanillaShader = family == null ? cachedShader(shader) : cachedForcedShader(shader, family);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) return false;
        AvelProgram program = draw.program();
        boolean isPlainBlock = drawsPlainBlock(shader, AvelShaderHooks.boundVertexFormat());
        AvelVertexLayout layout = isPlainBlock ? layoutForExact(DefaultVertexFormat.BLOCK) : vanillaShader.layout();
        AvelProgram.Variant variant = program.pollDrawVariant(layout, draw.alphaTest().canDiscard());
        if (variant == null || variant.isFailed()) return false;
        this.executor.captureHostState(this.hostStateBeforeDraw, DRAW_HOST_STATE);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(program.stem());
        pass.retainRenderTarget();
        if (!bindDraw(pass, shader, vanillaShader, draw, variant)) return false;
        this.boundPass = pass;
        this.isBoundForPlainBlock = isPlainBlock;
        return true;
    }

    public ChaosGpuPipeline bindRetained(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return bindChaosGeometry(pass, shader, injections, AvelVertexLayouts.chaosEngine());
    }

    public ChaosGpuPipeline bindEffect(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return bindChaosGeometry(pass, shader, injections, cachedShader(shader).layout());
    }

    public ChaosGpuPipeline bindForeign(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVertexLayout layout) {
        AvelVanillaShader vanillaShader = this.forcedFamily == null ? cachedShader(shader) : cachedForcedShader(shader, this.forcedFamily);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) return null;
        AvelProgram.Variant variant = draw.program().pollDrawVariant(layout, draw.alphaTest().canDiscard());
        if (variant == null || variant.isFailed()) return null;
        return bindVariant(pass, shader, vanillaShader, draw, draw.program(), variant);
    }

    private ChaosGpuPipeline bindChaosGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections, AvelVertexLayout layout) {
        AvelVanillaShader vanillaShader = cachedShader(shader);
        Draw draw = drawFor(shader, vanillaShader);
        if (draw.keepsVanilla()) return null;
        AvelProgram program = injections.isEmpty() ? draw.program() : this.library.program(draw.kind(), AvelVanillaDraws.withInjections(draw.program().injections(), injections));
        if (program == null) return null;
        AvelProgram.Variant variant = program.drawVariant(layout, draw.alphaTest().canDiscard());
        if (variant.isFailed()) return null;
        return bindVariant(pass, shader, vanillaShader, draw, program, variant);
    }

    private ChaosGpuPipeline bindVariant(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVanillaShader vanillaShader, Draw draw, AvelProgram program, AvelProgram.Variant variant) {
        this.executor.captureHostState(this.hostStateBeforeDraw, DRAW_HOST_STATE);
        this.frameState.setBindingVanillaShader(true);
        try {
            writeDrawUniforms(shader, vanillaShader, draw);
            this.gbufferBinding.bindDraw(pass, program, variant);
            writeCoreShaderUniforms(pass, shader, variant.pipeline());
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
        return this.boundPass == null || this.boundShaderFormat != DefaultVertexFormat.BLOCK || !isBlockFamily(drawFormat) || drawsPlainBlock(drawFormat) == this.isBoundForPlainBlock;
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
        if (pass == null) return;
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
            this.draws.collectCompilations(shader.getName(), cachedShader(shader), warmup);
        }
    }

    public boolean interceptUniform(Uniform uniform) {
        if (this.boundPass == null) return false;
        this.drawUniforms.captureVanillaUniform(uniform);
        return true;
    }

    private boolean bindDraw(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVanillaShader vanillaShader, Draw draw, AvelProgram.Variant variant) {
        AvelProgram program = draw.program();
        this.frameState.setBindingVanillaShader(true);
        try {
            writeDrawUniforms(shader, vanillaShader, draw);
            this.gbufferBinding.bindDraw(pass, program, variant);
            writeCoreShaderUniforms(pass, shader, variant.pipeline());
            if (shouldBeaconBeamWriteDepth(draw.kind()) || draw.writesShadowDepth()) RenderSystem.depthMask(true);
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

    private static void writeCoreShaderUniforms(ChaosGpuRenderPass pass, ShaderInstance shader, ChaosGpuPipeline pipeline) {
        AvslCoreShader coreShader = ((AvelVanillaShader.Holder) shader).avel$coreShader();
        if (coreShader == null) return;
        for (AvslCoreShader.DrawUniform drawUniform : coreShader.drawUniforms()) {
            Uniform uniform = shader.getUniform(drawUniform.vanillaName());
            int slot = pipeline.uniform(drawUniform.glslName());
            if (uniform != null && slot >= 0) writeCoreShaderUniform(pass, slot, uniform);
        }
    }

    private static void writeCoreShaderUniform(ChaosGpuRenderPass pass, int slot, Uniform uniform) {
        int type = uniform.getType();
        if (type <= Uniform.UT_INT4) {
            IntBuffer values = uniform.getIntBuffer();
            switch (uniform.getCount()) {
                case 1 -> pass.uniformInt(slot, values.get(0));
                case 2 -> pass.uniformInt2(slot, values.get(0), values.get(1));
                default -> pass.uniformInt3(slot, values.get(0), values.get(1), values.get(2));
            }
        } else if (type <= Uniform.UT_FLOAT4) {
            FloatBuffer values = uniform.getFloatBuffer();
            switch (uniform.getCount()) {
                case 1 -> pass.uniformFloat(slot, values.get(0));
                case 2 -> pass.uniformFloat2(slot, values.get(0), values.get(1));
                case 3 -> pass.uniformFloat3(slot, values.get(0), values.get(1), values.get(2));
                default -> pass.uniformFloat4(slot, values.get(0), values.get(1), values.get(2), values.get(3));
            }
        } else if (type == Uniform.UT_MAT4) {
            pass.uniformMatrix4(slot, uniform.getFloatBuffer());
        }
    }

    private boolean shouldBeaconBeamWriteDepth(AvelProgramKind kind) {
        return this.doesBeaconBeamWriteDepth && kind == AvelProgramKind.GBUFFERS_BEACONBEAM && !this.frameState.isShadowPass();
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
            cached = new AvelVanillaShader(this, dimension, providedFamily(shader), modProgram(shader), shaderInjections(shader), AvelRenderStage.forVanillaShader(shader.getName(), AvelVanillaShader.PHASE_RENDER_STAGE), layoutFor(shader.getVertexFormat()));
            holder.avel$setVanillaShader(cached);
        }
        return cached;
    }

    private AvelVanillaShader cachedForcedShader(ShaderInstance shader, AvelProgramFamily family) {
        Map<AvelProgramFamily, AvelVanillaShader> byFamily = this.forcedShaders.computeIfAbsent(shader, key -> new EnumMap<>(AvelProgramFamily.class));
        AvelVanillaShader cached = byFamily.get(family);
        AvelDimension dimension = this.library.dimension();
        if (cached == null || !cached.isCurrentFor(this, dimension)) {
            cached = new AvelVanillaShader(this, dimension, family, null, shaderInjections(shader), AvelRenderStage.forVanillaShader(shader.getName(), AvelVanillaShader.PHASE_RENDER_STAGE), layoutFor(shader.getVertexFormat()));
            byFamily.put(family, cached);
        }
        return cached;
    }

    private Draw drawFor(ShaderInstance shader, AvelVanillaShader vanillaShader) {
        return this.draws.drawFor(shader.getName(), vanillaShader);
    }

    private AvelProgramFamily providedFamily(ShaderInstance shader) {
        AvslCoreShader coreShader = ((AvelVanillaShader.Holder) shader).avel$coreShader();
        if (coreShader != null) return coreShader.family();
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelProgramFamily family = provider.familyFor(shader);
            if (family != null) return family;
        }
        return null;
    }

    private AvelModProgram modProgram(ShaderInstance shader) {
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelModProgram program = provider.programFor(shader);
            if (program != null) return program;
        }
        return null;
    }

    private List<AvelShaderInjection> shaderInjections(ShaderInstance shader) {
        List<AvelShaderInjection> injections = new ArrayList<>(0);
        AvslCoreShader coreShader = ((AvelVanillaShader.Holder) shader).avel$coreShader();
        if (coreShader != null) injections.add(coreShader.injection());
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelShaderInjection injection = provider.injection(shader);
            if (injection != null && !injection.isEmpty()) injections.add(injection);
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
