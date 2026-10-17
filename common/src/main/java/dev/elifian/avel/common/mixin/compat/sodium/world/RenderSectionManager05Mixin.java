//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.sodium.world;
//$$
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import dev.elifian.avel.common.compat.sodium.vertex.AvelSodium05ChunkVertex;
//$$ import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.executor.ChunkBuilder;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$
//$$ @Mixin(value = RenderSectionManager.class, remap = false)
//$$ abstract class RenderSectionManager05Mixin {
    //$$ @WrapOperation(method = "<init>", at = @At(value = "NEW",
            //$$ target = "me/jellysquid/mods/sodium/client/render/chunk/DefaultChunkRenderer"),
            //$$ require = 0, remap = false)
    //$$ private DefaultChunkRenderer avel$chooseRendererVertexType(RenderDevice device,
            //$$ ChunkVertexType sodiumVertexType, Operation<DefaultChunkRenderer> newRenderer) {
        //$$ return newRenderer.call(device, AvelSodium05ChunkVertex.chooseForNewSectionManager(sodiumVertexType));
    //$$ }
//$$
    //$$ @WrapOperation(method = "<init>", at = @At(value = "NEW",
            //$$ target = "me/jellysquid/mods/sodium/client/render/chunk/compile/executor/ChunkBuilder"),
            //$$ require = 0, remap = false)
    //$$ private ChunkBuilder avel$matchBuilderToRendererVertexType(ClientLevel level,
            //$$ ChunkVertexType sodiumVertexType, Operation<ChunkBuilder> newBuilder) {
        //$$ return newBuilder.call(level, AvelSodium05ChunkVertex.currentVertexType(sodiumVertexType));
    //$$ }
//$$ }
//#endif
