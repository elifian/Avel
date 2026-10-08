//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium;
//$$
//$$ import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenSodium05ChunkVertex;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$
//$$ @Mixin(value = RenderRegion.DeviceResources.class, remap = false)
//$$ abstract class RenderRegionDeviceResources05Mixin {
    //$$ @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            //$$ target = "Lme/jellysquid/mods/sodium/client/gl/arena/GlBufferArena;<init>(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;IILme/jellysquid/mods/sodium/client/gl/arena/staging/StagingBuffer;)V",
            //$$ ordinal = 0), index = 2, require = 0, remap = false)
    //$$ private int chaosLumen$sizeVertexArenaForCurrentStride(int sodiumVertexStride) {
        //$$ return LumenSodium05ChunkVertex.currentVertexStride(sodiumVertexStride);
    //$$ }
//$$ }
//#endif
