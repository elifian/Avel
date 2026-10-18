package dev.elifian.avel.common.mixin.compat.sodium.render;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import java.util.Map;
//$$ import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Mixin(value = ShaderChunkRenderer.class, remap = false)
//$$ abstract class ShaderChunkRendererMixin {
    //$$ @Unique
    //$$ private static VertexFormat avel$cachedProgramFormat;
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ private static Map<?, ?> programs;
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ private static Map<?, ?> oitPrograms;
//$$
    //$$ @Shadow
    //$$ @Final
    //$$ protected VertexFormat vertexFormat;
//$$
    //$$ @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    //$$ private void avel$forgetProgramsOfOtherVertexFormat(CallbackInfo ci) {
        //$$ if (this.vertexFormat != avel$cachedProgramFormat) {
            //$$ programs.clear();
            //$$ oitPrograms.clear();
            //$$ avel$cachedProgramFormat = this.vertexFormat;
        //$$ }
    //$$ }
//$$ }
//#else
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
//#endif
