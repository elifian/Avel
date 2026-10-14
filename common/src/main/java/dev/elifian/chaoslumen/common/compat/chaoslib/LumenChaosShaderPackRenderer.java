package dev.elifian.chaoslumen.common.compat.chaoslib;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.api.render.ChaosShaderPackRenderer;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslumen.common.api.surface.LumenGbuffer;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;

public final class LumenChaosShaderPackRenderer implements ChaosShaderPackRenderer {
    private final LumenChaosShaderEffects shaderEffects = new LumenChaosShaderEffects();
    private final LumenGbuffer gbuffer;
    private LumenRuntime boundRuntime;

    private LumenChaosShaderPackRenderer(LumenGbuffer gbuffer) {
        this.gbuffer = gbuffer;
    }

    public static void register(LumenGbuffer gbuffer) {
        ChaosShaderPackRenderer.register(new LumenChaosShaderPackRenderer(gbuffer));
    }

    @Override
    public boolean isActive() {
        return LumenWorld.isActive();
    }

    @Override
    public boolean isRenderingShadow() {
        return LumenWorld.runtime().isRenderingShadow();
    }

    @Override
    public ChaosGpuPipeline bindRetainedProgram(ChaosGpuRenderPass pass, @Nullable ChaosShaderEffect effect) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            return null;
        }
        LumenRuntime runtime = LumenWorld.runtime();
        return bound(runtime, runtime.bindRetainedGeometry(pass, shader,
                this.shaderEffects.engineInjections(effect, this.gbuffer.describe())));
    }

    @Override
    public ChaosGpuPipeline bindEffectProgram(ChaosGpuRenderPass pass, ChaosShaderEffect effect) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            return null;
        }
        LumenRuntime runtime = LumenWorld.runtime();
        return bound(runtime, runtime.bindEffectGeometry(pass, shader,
                this.shaderEffects.instanceInjections(effect, this.gbuffer.describe())));
    }

    @Override
    public void unbindProgram() {
        LumenRuntime runtime = this.boundRuntime;
        if (runtime != null) {
            this.boundRuntime = null;
            runtime.releaseChaosGeometry();
        }
    }

    private ChaosGpuPipeline bound(LumenRuntime runtime, ChaosGpuPipeline pipeline) {
        if (pipeline != null) {
            this.boundRuntime = runtime;
        }
        return pipeline;
    }
}
