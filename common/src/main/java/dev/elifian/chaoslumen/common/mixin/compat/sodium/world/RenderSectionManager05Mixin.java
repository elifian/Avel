//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium.world;
//$$
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenSodium05ChunkVertex;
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
    //$$ private DefaultChunkRenderer chaosLumen$chooseRendererVertexType(RenderDevice device,
            //$$ ChunkVertexType sodiumVertexType, Operation<DefaultChunkRenderer> newRenderer) {
        //$$ return newRenderer.call(device, LumenSodium05ChunkVertex.chooseForNewSectionManager(sodiumVertexType));
    //$$ }
//$$
    //$$ @WrapOperation(method = "<init>", at = @At(value = "NEW",
            //$$ target = "me/jellysquid/mods/sodium/client/render/chunk/compile/executor/ChunkBuilder"),
            //$$ require = 0, remap = false)
    //$$ private ChunkBuilder chaosLumen$matchBuilderToRendererVertexType(ClientLevel level,
            //$$ ChunkVertexType sodiumVertexType, Operation<ChunkBuilder> newBuilder) {
        //$$ return newBuilder.call(level, LumenSodium05ChunkVertex.currentVertexType(sodiumVertexType));
    //$$ }
//$$ }
//#endif
