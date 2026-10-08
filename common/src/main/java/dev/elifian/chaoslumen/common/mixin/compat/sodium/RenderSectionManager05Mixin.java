//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium;
//$$
//$$ import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenSodium05ChunkVertex;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$
//$$ @Mixin(value = RenderSectionManager.class, remap = false)
//$$ abstract class RenderSectionManager05Mixin {
    //$$ @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            //$$ target = "Lme/jellysquid/mods/sodium/client/render/chunk/DefaultChunkRenderer;<init>(Lme/jellysquid/mods/sodium/client/gl/device/RenderDevice;Lme/jellysquid/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;)V"),
            //$$ index = 1, require = 0, remap = false)
    //$$ private ChunkVertexType chaosLumen$chooseRendererVertexType(ChunkVertexType sodiumVertexType) {
        //$$ return LumenSodium05ChunkVertex.chooseForNewSectionManager(sodiumVertexType);
    //$$ }
//$$
    //$$ @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            //$$ target = "Lme/jellysquid/mods/sodium/client/render/chunk/compile/executor/ChunkBuilder;<init>"),
            //$$ index = 1, require = 0, remap = false)
    //$$ private ChunkVertexType chaosLumen$matchBuilderToRendererVertexType(ChunkVertexType sodiumVertexType) {
        //$$ return LumenSodium05ChunkVertex.currentVertexType(sodiumVertexType);
    //$$ }
//$$ }
//#endif
