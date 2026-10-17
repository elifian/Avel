//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.render.client.geometry;
//$$
//$$ import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import dev.elifian.avel.common.world.terrain.AvelVanillaBlockVertex;
//$$ import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$
//$$ @Mixin(ChunkRenderDispatcher.RenderChunk.class)
//$$ abstract class RenderChunkMixin {
    //$$ @ModifyExpressionValue(method = "beginLayer", at = @At(value = "FIELD",
            //$$ target = "Lcom/mojang/blaze3d/vertex/DefaultVertexFormat;"
            //$$ + "BLOCK:Lcom/mojang/blaze3d/vertex/VertexFormat;"),
            //$$ require = 0)
    //$$ private VertexFormat avel$pickTerrainLayerFormat(VertexFormat format) {
        //$$ return AvelVanillaBlockVertex.terrainFormat(format);
    //$$ }
//$$ }
//#endif
