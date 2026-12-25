//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.draw;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.runtime.AvelPackAssembly;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.DrawPass;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.frame.AvelGraphFrame;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;

/**
 * Takes vanilla shader batches, ChaosLib geometry and Flywheel draws over with the bound plan's programs through the
 * frame's scene draws. Vanilla binds in {@link #apply} and draws its batches with GL itself until {@link #release}.
 * Render thread only.
 */
public final class AvelVanillaShaderBinding {
    /** GL depth, cull and offset stay as vanilla set them; only the blend is tracked. */
    private static final ChaosGpuRenderState LIVE_HOST_STATE = ChaosGpuRenderState.create();

    private final ChaosGpuExecutor executor;
    private final AvelFrameState frameState;
    private final AvelDrawUniforms drawUniforms;
    private final AvelGraphFrame frame;
    private final AvelPackAssembly assembly;
    private final Supplier<List<AvelProgramProvider>> programProviders;
    private final Runnable bindMaterialIds;
    private final boolean doesBeaconBeamWriteDepth;
    private final Map<VertexFormat, AvelVertexLayout> layoutsByFormat = new IdentityHashMap<>();
    private final Map<ShaderInstance, Map<AvelProgramFamily, AvelVanillaShader>> forcedShaders = new IdentityHashMap<>();
    private final AvelParticleDraws particleDraws;
    /** The vanilla batches open between {@link #apply} and {@link #release}. */
    private final AvelSceneBatch shaderBatch = new AvelSceneBatch();
    /** The ChaosLib or Flywheel draw open between a bind and {@link #releaseRetained}. */
    private final AvelSceneBatch geometryBatch = new AvelSceneBatch();
    private @Nullable ChaosGpuRenderPass shaderPass;
    private boolean isBoundForPlainBlock;
    private VertexFormat boundShaderFormat;
    private @Nullable AvelProgramFamily forcedFamily;

    public AvelVanillaShaderBinding(ChaosGpuExecutor executor, AvelFrameState frameState, AvelDrawUniforms drawUniforms, AvelGraphFrame frame, AvelPackAssembly assembly, Supplier<List<AvelProgramProvider>> programProviders, Runnable bindMaterialIds, boolean doesBeaconBeamWriteDepth) {
        this.executor = executor;
        this.frameState = frameState;
        this.drawUniforms = drawUniforms;
        this.frame = frame;
        this.assembly = assembly;
        this.programProviders = programProviders;
        this.bindMaterialIds = bindMaterialIds;
        this.doesBeaconBeamWriteDepth = doesBeaconBeamWriteDepth;
        this.particleDraws = new AvelParticleDraws(programProviders);
    }

    public boolean canTakeOverDraws() {
        return !this.frame.skyOverride().isBound() && this.frameState.isFrameActive() && this.shaderPass == null && this.frameState.isDrawingGeometry();
    }

    /** Binds the plan's program for the shader's next batches; a false return leaves them to vanilla. */
    public boolean apply(ShaderInstance shader, VertexFormat boundFormat) {
        AvelSceneDraws sceneDraws = this.frame.sceneDraws();
        AvelWorldPhase phase = this.frameState.geometryPhase();
        if (sceneDraws == null || phase == null || !canTakeOverDraws()) return false;
        AvelVanillaShader vanillaShader = familyShader(shader);
        boolean isPlainBlock = drawsPlainBlock(shader, boundFormat);
        if (isPlainBlock) vanillaShader = vanillaShader.variant(layoutForExact(DefaultVertexFormat.BLOCK), List.of());
        DrawPass drawPass = drawPass();
        AvelDrawKey key = vanillaShader.drawKey(shader.getName(), phase, drawPass, this.frameState.haveDeferredPassesRun());
        if (key == null || !sceneDraws.covers(key)) return false;
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(shader.getName());
        ChaosGpuPipeline pipeline = this.shaderBatch.begin(sceneDraws, pass, key, AvelBlendTracker.current(), LIVE_HOST_STATE, albedo(key), drawFlags(shader), null);
        if (pipeline == null) {
            pass.close();
            return false;
        }
        writeDrawUniforms(shader, vanillaShader, key);
        writeCoreShaderUniforms(pass, shader, pipeline);
        boolean writesBeaconDepth = key.drawKind() == AvelGraphDrawKind.BEACON_BEAM && this.doesBeaconBeamWriteDepth && drawPass != DrawPass.SHADOW;
        if (writesBeaconDepth || AvelDrawClass.writesShadowDepth(shader.getName(), vanillaShader.providedFamily(), phase, drawPass)) RenderSystem.depthMask(true);
        this.shaderPass = pass;
        this.isBoundForPlainBlock = isPlainBlock;
        return true;
    }

    /** Ends the bind of {@link #apply} after vanilla drew its batches; no-op when none is open. */
    public void release() {
        ChaosGpuRenderPass pass = this.shaderPass;
        if (pass == null) return;
        this.shaderPass = null;
        this.shaderBatch.end();
        pass.close();
        resetDrawState();
    }

    public @Nullable ChaosGpuPipeline bindRetained(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return bindGeometry(pass, shader, cachedShader(shader).variant(AvelVertexLayouts.chaosEngine(), injections));
    }

    public @Nullable ChaosGpuPipeline bindEffect(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        AvelVanillaShader vanillaShader = cachedShader(shader);
        return bindGeometry(pass, shader, vanillaShader.variant(vanillaShader.layout(), injections));
    }

    public @Nullable ChaosGpuPipeline bindForeign(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVertexLayout layout) {
        AvelVanillaShader vanillaShader = this.forcedFamily == null ? cachedShader(shader) : cachedForcedShader(shader, this.forcedFamily);
        return bindGeometry(pass, shader, vanillaShader.variant(layout, List.of()));
    }

    /** Binds the plan's program into a pass the host opened and draws itself, ChaosLib and Flywheel geometry. */
    private @Nullable ChaosGpuPipeline bindGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVanillaShader vanillaShader) {
        AvelSceneDraws sceneDraws = this.frame.sceneDraws();
        AvelWorldPhase phase = this.frameState.geometryPhase();
        if (sceneDraws == null || phase == null || !canTakeOverDraws()) return null;
        AvelDrawKey key = vanillaShader.drawKey(shader.getName(), phase, drawPass(), this.frameState.haveDeferredPassesRun());
        if (key == null || !sceneDraws.covers(key)) return null;
        ChaosGpuPipeline pipeline = this.geometryBatch.begin(sceneDraws, pass, key, AvelBlendTracker.current(), LIVE_HOST_STATE, albedo(key), drawFlags(shader), null);
        if (pipeline == null) return null;
        writeDrawUniforms(shader, vanillaShader, key);
        this.drawUniforms.upload();
        writeCoreShaderUniforms(pass, shader, pipeline);
        return pipeline;
    }

    public void releaseRetained() {
        if (!this.geometryBatch.isOpen()) return;
        this.geometryBatch.end();
        resetDrawState();
    }

    /** Writes the draw state of a terrain layer and returns the scene draws its batches begin with, or null. */
    public @Nullable AvelSceneDraws terrainDraws(TerrainLayer layer, boolean isShadow) {
        AvelSceneDraws sceneDraws = this.frame.sceneDraws();
        if (sceneDraws == null || !this.frameState.isFrameActive() || !this.frameState.isDrawingGeometry() || this.frameState.isShadowPass() != isShadow) return null;
        this.drawUniforms.writeTerrainDraw(layer);
        return sceneDraws;
    }

    public boolean matches(VertexFormat drawFormat) {
        return this.shaderPass == null || this.boundShaderFormat != DefaultVertexFormat.BLOCK || !isBlockFamily(drawFormat) || drawsPlainBlock(drawFormat) == this.isBoundForPlainBlock;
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

    /** Draws the next shaders as the family, or by their own class for null; closes an open vanilla bind first. */
    public void forceFamily(@Nullable AvelProgramFamily family) {
        release();
        this.forcedFamily = family;
    }

    /** Adds the draw keys of the shaders' batches in every phase they draw in, for the plan warmup. */
    public void collectDrawKeys(Collection<ShaderInstance> shaders, Collection<AvelDrawKey> keys) {
        for (ShaderInstance shader : shaders) cachedShader(shader).collectDrawKeys(shader.getName(), this.assembly.particleOrdering(), keys);
    }

    public boolean interceptUniform(Uniform uniform) {
        if (this.shaderPass == null) return false;
        this.drawUniforms.captureVanillaUniform(uniform);
        return true;
    }

    private DrawPass drawPass() {
        return AvelVanillaShader.drawPass(this.frameState.isShadowPass(), this.frameState.haveDeferredPassesRun(), this.assembly.particleOrdering());
    }

    private @Nullable ChaosGpuTexture albedo(AvelDrawKey key) {
        return key.hasUv0() ? this.executor.hostGlobals().shaderTexture(0) : null;
    }

    private int drawFlags(ShaderInstance shader) {
        return AvelDrawClass.drawFlags(shader.getName()) | this.particleDraws.drawFlags();
    }

    private void writeDrawUniforms(ShaderInstance shader, AvelVanillaShader vanillaShader, AvelDrawKey key) {
        this.drawUniforms.writeVanillaShaderUniforms(shader);
        this.bindMaterialIds.run();
        this.drawUniforms.writeAlphaTest(key.alphaTest());
        this.drawUniforms.writeVanillaDrawRenderStage(vanillaShader.renderStage(this.drawUniforms.renderStage()));
        this.particleDraws.writeDrawState(this.drawUniforms);
    }

    private void resetDrawState() {
        this.particleDraws.resetDrawState(this.drawUniforms);
        this.drawUniforms.writeBufferMotion(null);
    }

    private static void writeCoreShaderUniforms(ChaosGpuRenderPass pass, ShaderInstance shader, ChaosGpuPipeline pipeline) {
        AvelCoreProgram coreShader = ((AvelVanillaShader.Holder) shader).avel$coreShader();
        if (coreShader == null) return;
        for (AvelCoreProgram.DrawUniform drawUniform : coreShader.pack(Set.of()).drawUniforms()) {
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

    private AvelVanillaShader familyShader(ShaderInstance shader) {
        AvelProgramFamily family = this.forcedFamily != null ? this.forcedFamily : this.particleDraws.familyFor(shader);
        return family == null ? cachedShader(shader) : cachedForcedShader(shader, family);
    }

    private AvelVanillaShader cachedShader(ShaderInstance shader) {
        AvelVanillaShader.Holder holder = (AvelVanillaShader.Holder) shader;
        AvelVanillaShader cached = holder.avel$vanillaShader();
        if (cached == null || !cached.isCurrentFor(this)) {
            cached = new AvelVanillaShader(this, providedFamily(shader), shaderInjections(shader), AvelRenderStage.forVanillaShader(shader.getName(), AvelVanillaShader.PHASE_RENDER_STAGE), layoutFor(shader.getVertexFormat()), readsOnlyHostInputs(shader));
            holder.avel$setVanillaShader(cached);
        }
        return cached;
    }

    private AvelVanillaShader cachedForcedShader(ShaderInstance shader, AvelProgramFamily family) {
        Map<AvelProgramFamily, AvelVanillaShader> byFamily = this.forcedShaders.computeIfAbsent(shader, key -> new EnumMap<>(AvelProgramFamily.class));
        AvelVanillaShader cached = byFamily.get(family);
        if (cached == null) {
            cached = new AvelVanillaShader(this, family, shaderInjections(shader), AvelRenderStage.forVanillaShader(shader.getName(), AvelVanillaShader.PHASE_RENDER_STAGE), layoutFor(shader.getVertexFormat()), readsOnlyHostInputs(shader));
            byFamily.put(family, cached);
        }
        return cached;
    }

    private static boolean readsOnlyHostInputs(ShaderInstance shader) {
        return AvelDrawClass.readsOnlyHostInputs(AvelCoreProgram.Host.current(), ((AvelVanillaShader.Holder) shader).avel$declaredBindings());
    }

    private @Nullable AvelProgramFamily providedFamily(ShaderInstance shader) {
        AvelCoreProgram coreShader = ((AvelVanillaShader.Holder) shader).avel$coreShader();
        if (coreShader != null) return coreShader.family();
        for (AvelProgramProvider provider : this.programProviders.get()) {
            AvelProgramFamily family = provider.familyFor(shader);
            if (family != null) return family;
        }
        return null;
    }

    private List<AvelShaderInjection> shaderInjections(ShaderInstance shader) {
        List<AvelShaderInjection> injections = new ArrayList<>(0);
        AvelCoreProgram coreShader = ((AvelVanillaShader.Holder) shader).avel$coreShader();
        if (coreShader != null) injections.addAll(coreShader.pack(Set.of()).injections());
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
            layout = AvelVertexLayouts.vanilla(format.getElementAttributeNames());
            this.layoutsByFormat.put(format, layout);
        }
        return layout;
    }
}
