//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.render.client;
//$$
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import dev.elifian.chaoslumen.common.world.terrain.LumenVanillaBlockVertex;
//$$ import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$
//$$ @Mixin(ChunkRenderDispatcher.RenderChunk.class)
//$$ abstract class RenderChunkMixin {
    //$$ @ModifyArg(method = "beginLayer", at = @At(value = "INVOKE",
            //$$ target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;begin(Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;)V"),
            //$$ index = 1, require = 0)
    //$$ private VertexFormat chaosLumen$pickTerrainLayerFormat(VertexFormat format) {
        //$$ return LumenVanillaBlockVertex.terrainFormat(format);
    //$$ }
//$$ }
//#endif
