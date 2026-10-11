package dev.elifian.chaoslumen.common.compat.chaoslib;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.api.render.ChaosShaderPackRenderer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.minecraft.client.renderer.ShaderInstance;

public final class LumenChaosShaderPackRenderer implements ChaosShaderPackRenderer {
    private LumenRuntime boundRuntime;

    public static void register() {
        ChaosShaderPackRenderer.register(new LumenChaosShaderPackRenderer());
    }

    @Override
    public boolean isActive() {
        return LumenWorld.isActive();
    }

    @Override
    public ChaosGpuPipeline bindRetainedProgram(ChaosGpuRenderPass pass) {
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            return null;
        }
        LumenRuntime runtime = LumenWorld.runtime();
        ChaosGpuPipeline pipeline = runtime.bindRetainedGeometry(pass, shader);
        if (pipeline != null) {
            this.boundRuntime = runtime;
        }
        return pipeline;
    }

    @Override
    public void unbindRetainedProgram() {
        LumenRuntime runtime = this.boundRuntime;
        if (runtime != null) {
            this.boundRuntime = null;
            runtime.releaseRetainedGeometry();
        }
    }
}
