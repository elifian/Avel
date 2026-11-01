//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.compat.sodium.AvelSodiumLightBlocks;
import dev.elifian.avel.common.world.terrain.AvelTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
//#else
import net.minecraft.client.resources.model.BakedModel;
//#endif

@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
abstract class ChunkBuilderMeshingTaskMixin {
//#if MC >= 26.3
    //$$ private static final String RENDER_MODEL = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V";
//#else
    private static final String RENDER_MODEL = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V";
//#endif

    @Inject(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;set(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;", ordinal = 1, remap = true), require = 0, remap = false)
    private void avel$voxelizeLightBlock(CallbackInfoReturnable<?> cir, @Local ChunkBuildBuffers buffers, @Local BlockState state, @Local(ordinal = 0) BlockPos.MutableBlockPos pos) {
        AvelSodiumLightBlocks.voxelize(buffers, state, pos);
    }

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = RENDER_MODEL), require = 0, remap = false)
//#if MC >= 26.3
    //$$ private void avel$renderModelInsideBlockContext(BlockRenderer renderer, BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin, Operation<Void> renderModel) {
//#else
    private void avel$renderModelInsideBlockContext(BlockRenderer renderer, BakedModel model, BlockState state, BlockPos pos, BlockPos origin, Operation<Void> renderModel) {
//#endif
        AvelTerrainVertex.beginBlock(state, pos.getX(), pos.getY(), pos.getZ());
        try {
            renderModel.call(renderer, model, state, pos, origin);
        } finally {
            AvelTerrainVertex.endBlock();
        }
    }

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/FluidRenderer;render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;)V"), require = 0, remap = false)
    private void avel$renderFluidInsideBlockContext(FluidRenderer renderer, LevelSlice slice, BlockState state, FluidState fluid, BlockPos pos, BlockPos offset, TranslucentGeometryCollector collector, ChunkBuildBuffers buffers, Operation<Void> renderFluid) {
        AvelTerrainVertex.beginFluid(state, fluid, pos.getX(), pos.getY(), pos.getZ());
        try {
            renderFluid.call(renderer, slice, state, fluid, pos, offset, collector, buffers);
        } finally {
            AvelTerrainVertex.endBlock();
        }
    }
}
