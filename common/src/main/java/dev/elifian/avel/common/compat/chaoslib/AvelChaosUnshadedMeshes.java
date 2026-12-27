//#file-if MC >= 26.3
package dev.elifian.avel.common.compat.chaoslib;

import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.chaoslib.common.api.render.ChaosShaderPackRenderer;
import dev.elifian.chaoslib.common.api.shader.ChaosShaderEffect;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Reports Avel's packs to ChaosLib as unable to shade its meshes: Avel builds no Vulkan programs for them. */
public final class AvelChaosUnshadedMeshes implements ChaosShaderPackRenderer {
    private AvelChaosUnshadedMeshes() {
    }

    public static void register() {
        ChaosShaderPackRenderer.register(new AvelChaosUnshadedMeshes());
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
    public boolean shadesRetainedGeometry() {
        return false;
    }

    @Override
    public boolean isRenderingShadow() {
        return AvelWorld.runtime().isRenderingShadow();
    }

    @Override
    public @Nullable ChaosGpuPipeline bindRetainedProgram(ChaosGpuRenderPass pass, @Nullable ChaosShaderEffect effect, @Nullable Block blockEntityBlock) {
        return null;
    }

    @Override
    public @Nullable ChaosGpuPipeline bindEffectProgram(ChaosGpuRenderPass pass, ChaosShaderEffect effect) {
        return null;
    }

    @Override
    public void unbindProgram() {
    }
}
