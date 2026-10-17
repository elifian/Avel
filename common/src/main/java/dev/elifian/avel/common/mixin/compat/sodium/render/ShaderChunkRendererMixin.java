package dev.elifian.avel.common.mixin.compat.sodium.render;

import dev.elifian.avel.common.compat.sodium.AvelSodiumProgramTakeover;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#else
//$$ import me.jellysquid.mods.sodium.client.gl.shader.GlProgram;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.ShaderChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class ShaderChunkRendererMixin {
    @Shadow
    protected GlProgram<ChunkShaderInterface> activeProgram;

    @Inject(method = "begin", at = @At("RETURN"), remap = false)
    private void avel$bindPackProgram(TerrainRenderPass pass, CallbackInfo ci) {
        AvelSodiumProgramTakeover.bindPackProgram(pass, this.activeProgram);
    }

    @Inject(method = "end", at = @At("HEAD"), remap = false)
    private void avel$unbindPackProgram(TerrainRenderPass pass, CallbackInfo ci) {
        AvelSodiumProgramTakeover.unbindPackProgram();
    }
}
