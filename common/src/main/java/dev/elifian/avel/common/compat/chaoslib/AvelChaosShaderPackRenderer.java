package dev.elifian.avel.common.compat.chaoslib;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.api.render.ChaosShaderPackRenderer;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.avel.common.api.surface.AvelGbuffer;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelWorld;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;

public final class AvelChaosShaderPackRenderer implements ChaosShaderPackRenderer {
    private final AvelChaosShaderEffects shaderEffects = new AvelChaosShaderEffects();
    private final AvelGbuffer gbuffer;
    private AvelRuntime boundRuntime;

    private AvelChaosShaderPackRenderer(AvelGbuffer gbuffer) {
        this.gbuffer = gbuffer;
    }

    public static void register(AvelGbuffer gbuffer) {
        ChaosShaderPackRenderer.register(new AvelChaosShaderPackRenderer(gbuffer));
    }

    @Override
    public boolean isActive() {
        return AvelWorld.isActive();
    }

    @Override
    public boolean isRenderingShadow() {
        return AvelWorld.runtime().isRenderingShadow();
    }

    @Override
    public ChaosGpuPipeline bindRetainedProgram(ChaosGpuRenderPass pass, @Nullable ChaosShaderEffect effect) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            return null;
        }
        AvelRuntime runtime = AvelWorld.runtime();
        return bound(runtime, runtime.bindRetainedGeometry(pass, shader,
                this.shaderEffects.engineInjections(effect, this.gbuffer.describe())));
    }

    @Override
    public ChaosGpuPipeline bindEffectProgram(ChaosGpuRenderPass pass, ChaosShaderEffect effect) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            return null;
        }
        AvelRuntime runtime = AvelWorld.runtime();
        return bound(runtime, runtime.bindEffectGeometry(pass, shader,
                this.shaderEffects.instanceInjections(effect, this.gbuffer.describe())));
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
        if (pipeline != null) {
            this.boundRuntime = runtime;
        }
        return pipeline;
    }
}
