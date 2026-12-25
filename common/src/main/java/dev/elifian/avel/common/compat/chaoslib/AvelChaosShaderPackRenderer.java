//#file-if MC < 26.3
package dev.elifian.avel.common.compat.chaoslib;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.api.region.AvelRegionShape;
import dev.elifian.avel.common.api.region.AvelRegionView;
import dev.elifian.avel.common.api.surface.AvelGbuffer;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.chaoslib.common.api.render.ChaosSecondaryRegion;
import dev.elifian.chaoslib.common.api.render.ChaosSecondaryShape;
import dev.elifian.chaoslib.common.api.render.ChaosShaderPackRenderer;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.compat.shaderpack.ChaosShaderPackRendering;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

public final class AvelChaosShaderPackRenderer implements ChaosShaderPackRenderer {
    private static final String REGION_OWNER = "chaoslib";

    private final AvelChaosShaderEffects shaderEffects = new AvelChaosShaderEffects();
    private final AvelGbuffer gbuffer;
    private AvelRuntime boundRuntime;

    private AvelChaosShaderPackRenderer(AvelGbuffer gbuffer) {
        this.gbuffer = gbuffer;
    }

    public static void register(AvelGbuffer gbuffer) {
        AvelRuntimeManager.get().regions().register(REGION_OWNER, ChaosShaderPackRendering::renderSecondaryRegionPasses);
        AvelRuntimeManager.get().regions().setOverlay(REGION_OWNER, ChaosShaderPackRendering::drawSecondaryRegionOverlays);
        AvelRuntimeManager.get().registerUniformProvider(AvelChaosShaderEffects.SHARED_INPUTS.uniformProvider());
        ChaosShaderPackRenderer.register(new AvelChaosShaderPackRenderer(gbuffer));
    }

    @Override
    public boolean isActive() {
        return AvelWorld.isActive();
    }

    @Override
    public boolean isLoaded() {
        return AvelWorld.isInstalled();
    }

    @Override
    public boolean supportsSecondaryWorld() {
        return true;
    }

    @Override
    public boolean enterSecondaryRegion(ChaosSecondaryRegion region) {
        ChaosSecondaryShape shape = region.shape();
        AvelRegionShape regionShape = shape == null ? null : new AvelRegionShape(shape.screenToSurface(), shape.isOval(), shape.mask(), shape.flipsMask());
        AvelRegionView view = new AvelRegionView(region.level(), region.camera(), region.modelView(), region.projection(), region.partialTick(), region.x(), region.y(), region.width(), region.height(), regionShape);
        return AvelRuntimeManager.get().regions().beginRegion(view);
    }

    @Override
    public void exitSecondaryRegion() {
        AvelRuntimeManager.get().regions().endRegion();
    }

    @Override
    public boolean isRenderingShadow() {
        return AvelWorld.runtime().isRenderingShadow();
    }

    @Override
    public ChaosGpuPipeline bindRetainedProgram(ChaosGpuRenderPass pass, @Nullable ChaosShaderEffect effect, @Nullable Block blockEntityBlock) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) return null;
        AvelRuntime runtime = AvelWorld.runtime();
        return bound(runtime, AvelMaterialIds.bindRetained(blockEntityBlock, () -> runtime.bindRetainedGeometry(pass, shader, this.shaderEffects.engineInjections(effect, this.gbuffer.describe()))));
    }

    @Override
    public ChaosGpuPipeline bindEffectProgram(ChaosGpuRenderPass pass, ChaosShaderEffect effect) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) return null;
        AvelRuntime runtime = AvelWorld.runtime();
        return bound(runtime, runtime.bindEffectGeometry(pass, shader, this.shaderEffects.instanceInjections(effect, this.gbuffer.describe())));
    }

    @Override
    public void unbindProgram() {
        AvelRuntime runtime = this.boundRuntime;
        if (runtime != null) {
            this.boundRuntime = null;
            runtime.releaseChaosGeometry();
        }
    }

    private ChaosGpuPipeline bound(AvelRuntime runtime, ChaosGpuPipeline pipeline) {
        if (pipeline != null) this.boundRuntime = runtime;
        return pipeline;
    }
}
