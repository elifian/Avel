//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.mixin.compat.sodium.chunk;
//$$
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import com.llamalad7.mixinextras.sugar.Local;
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumLightBlocks;
//$$ import dev.elifian.avel.common.world.terrain.AvelTerrainVertex;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderContext;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
//$$ import me.jellysquid.mods.sodium.client.world.WorldSlice;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ @Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
//$$ abstract class ChunkBuilderMeshingTask05Mixin {
    //$$ @Inject(method = "execute(Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildContext;"
            //$$ + "Lme/jellysquid/mods/sodium/client/util/task/CancellationToken;"
            //$$ + ")Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            //$$ at = @At(value = "INVOKE",
                    //$$ target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;"
                    //$$ + "set(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;",
                    //$$ ordinal = 1, remap = true),
            //$$ require = 0, remap = false)
    //$$ private void avel$voxelizeLightBlock(CallbackInfoReturnable<?> cir, @Local ChunkBuildBuffers buffers,
            //$$ @Local BlockState state, @Local(ordinal = 0) BlockPos.MutableBlockPos pos) {
        //$$ AvelSodiumLightBlocks.voxelize(buffers, state, pos);
    //$$ }
//$$
    //$$ @WrapOperation(method = "execute(Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildContext;"
            //$$ + "Lme/jellysquid/mods/sodium/client/util/task/CancellationToken;"
            //$$ + ")Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            //$$ at = @At(value = "INVOKE",
                    //$$ target = "Lme/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;"
                    //$$ + "renderModel(Lme/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/"
                    //$$ + "BlockRenderContext;Lme/jellysquid/mods/sodium/client/render/chunk/compile/"
                    //$$ + "ChunkBuildBuffers;)V"),
            //$$ require = 0, remap = false)
    //$$ private void avel$renderModelInsideBlockContext(BlockRenderer renderer, BlockRenderContext context,
            //$$ ChunkBuildBuffers buffers, Operation<Void> renderModel) {
        //$$ if (!AvelSodiumCompat.usesExtendedVertexFormat()) {
            //$$ renderModel.call(renderer, context, buffers);
            //$$ return;
        //$$ }
        //$$ BlockPos pos = context.pos();
        //$$ AvelTerrainVertex.beginBlock(context.state(), pos.getX(), pos.getY(), pos.getZ());
        //$$ try {
            //$$ renderModel.call(renderer, context, buffers);
        //$$ } finally {
            //$$ AvelTerrainVertex.endBlock();
        //$$ }
    //$$ }
//$$
    //$$ @WrapOperation(method = "execute(Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildContext;"
            //$$ + "Lme/jellysquid/mods/sodium/client/util/task/CancellationToken;"
            //$$ + ")Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            //$$ at = @At(value = "INVOKE",
                    //$$ target = "Lme/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/FluidRenderer;"
                    //$$ + "render"),
            //$$ require = 0, remap = false)
    //$$ private void avel$renderFluidInsideBlockContext(FluidRenderer renderer, WorldSlice slice,
            //$$ FluidState fluid,
            //$$ BlockPos pos, BlockPos offset, ChunkBuildBuffers buffers, Operation<Void> renderFluid,
            //$$ @Local(ordinal = 0) BlockState containingBlock) {
        //$$ if (!AvelSodiumCompat.usesExtendedVertexFormat()) {
            //$$ renderFluid.call(renderer, slice, fluid, pos, offset, buffers);
            //$$ return;
        //$$ }
        //$$ AvelTerrainVertex.beginFluid(containingBlock, fluid, pos.getX(), pos.getY(), pos.getZ());
        //$$ try {
            //$$ renderFluid.call(renderer, slice, fluid, pos, offset, buffers);
        //$$ } finally {
            //$$ AvelTerrainVertex.endBlock();
        //$$ }
    //$$ }
//$$ }
//#endif
