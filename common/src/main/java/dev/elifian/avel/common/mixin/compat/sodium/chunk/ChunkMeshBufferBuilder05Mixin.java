//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.sodium.chunk;
//$$
//$$ import dev.elifian.avel.common.compat.sodium.vertex.AvelSodium05ChunkVertexEncoder;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.Material;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ @Mixin(value = ChunkMeshBufferBuilder.class, remap = false)
//$$ abstract class ChunkMeshBufferBuilder05Mixin {
    //$$ @Shadow
    //$$ @Final
    //$$ private ChunkVertexEncoder encoder;
//$$
    //$$ @Inject(method = "push", at = @At("HEAD"), require = 0, remap = false)
    //$$ private void avel$giveWholeQuadToAvelEncoder(ChunkVertexEncoder.Vertex[] vertices, Material material,
            //$$ CallbackInfo ci) {
        //$$ if (this.encoder instanceof AvelSodium05ChunkVertexEncoder avelEncoder) {
            //$$ avelEncoder.beginQuad(vertices);
        //$$ }
    //$$ }
//$$ }
//#endif
