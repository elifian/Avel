//#if MC < 1.21.1
//$$ package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;
//$$
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import com.llamalad7.mixinextras.sugar.Local;
//$$ import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumCompat;
//$$ import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumLightBlocks;
//$$ import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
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
    //$$ private void chaosLumen$voxelizeLightBlock(CallbackInfoReturnable<?> cir, @Local ChunkBuildBuffers buffers,
            //$$ @Local BlockState state, @Local(ordinal = 0) BlockPos.MutableBlockPos pos) {
        //$$ LumenSodiumLightBlocks.voxelize(buffers, state, pos);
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
    //$$ private void chaosLumen$renderModelInsideBlockContext(BlockRenderer renderer, BlockRenderContext context,
            //$$ ChunkBuildBuffers buffers, Operation<Void> renderModel) {
        //$$ if (!LumenSodiumCompat.usesExtendedVertexFormat()) {
            //$$ renderModel.call(renderer, context, buffers);
            //$$ return;
        //$$ }
        //$$ BlockPos pos = context.pos();
        //$$ LumenTerrainVertex.beginBlock(context.state(), pos.getX(), pos.getY(), pos.getZ());
        //$$ try {
            //$$ renderModel.call(renderer, context, buffers);
        //$$ } finally {
            //$$ LumenTerrainVertex.endBlock();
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
    //$$ private void chaosLumen$renderFluidInsideBlockContext(FluidRenderer renderer, WorldSlice slice,
            //$$ FluidState fluid,
            //$$ BlockPos pos, BlockPos offset, ChunkBuildBuffers buffers, Operation<Void> renderFluid,
            //$$ @Local(ordinal = 0) BlockState containingBlock) {
        //$$ if (!LumenSodiumCompat.usesExtendedVertexFormat()) {
            //$$ renderFluid.call(renderer, slice, fluid, pos, offset, buffers);
            //$$ return;
        //$$ }
        //$$ LumenTerrainVertex.beginFluid(containingBlock, fluid, pos.getX(), pos.getY(), pos.getZ());
        //$$ try {
            //$$ renderFluid.call(renderer, slice, fluid, pos, offset, buffers);
        //$$ } finally {
            //$$ LumenTerrainVertex.endBlock();
        //$$ }
    //$$ }
//$$ }
//#endif
