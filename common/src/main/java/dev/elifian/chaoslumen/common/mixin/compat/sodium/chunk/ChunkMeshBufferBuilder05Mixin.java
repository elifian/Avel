//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;
//$$
//$$ import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenSodium05ChunkVertexEncoder;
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
    //$$ private void chaosLumen$giveWholeQuadToLumenEncoder(ChunkVertexEncoder.Vertex[] vertices, Material material,
            //$$ CallbackInfo ci) {
        //$$ if (this.encoder instanceof LumenSodium05ChunkVertexEncoder lumenEncoder) {
            //$$ lumenEncoder.beginQuad(vertices);
        //$$ }
    //$$ }
//$$ }
//#endif
