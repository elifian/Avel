//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.sodium.render;
//$$
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import dev.elifian.avel.common.compat.sodium.vertex.AvelSodium05ChunkVertex;
//$$ import me.jellysquid.mods.sodium.client.gl.arena.GlBufferArena;
//$$ import me.jellysquid.mods.sodium.client.gl.arena.staging.StagingBuffer;
//$$ import me.jellysquid.mods.sodium.client.gl.device.CommandList;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$
//$$ @Mixin(value = RenderRegion.DeviceResources.class, remap = false)
//$$ abstract class RenderRegionDeviceResources05Mixin {
    //$$ @WrapOperation(method = "<init>", at = @At(value = "NEW",
            //$$ target = "me/jellysquid/mods/sodium/client/gl/arena/GlBufferArena", ordinal = 0),
            //$$ require = 0, remap = false)
    //$$ private GlBufferArena avel$sizeVertexArenaForCurrentStride(CommandList commandList, int initialCapacity,
            //$$ int sodiumVertexStride, StagingBuffer stagingBuffer, Operation<GlBufferArena> newArena) {
        //$$ return newArena.call(commandList, initialCapacity,
                //$$ AvelSodium05ChunkVertex.currentVertexStride(sodiumVertexStride), stagingBuffer);
    //$$ }
//$$ }
//#endif
