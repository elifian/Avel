//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumLightBlocks;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
abstract class ChunkBuilderMeshingTaskMixin {
    @Inject(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;"
            + "set(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;",
            ordinal = 1, remap = true), require = 0, remap = false)
    private void chaosLumen$voxelizeLightBlock(CallbackInfoReturnable<?> cir, @Local ChunkBuildBuffers buffers,
            @Local BlockState state, @Local(ordinal = 0) BlockPos.MutableBlockPos pos) {
        LumenSodiumLightBlocks.voxelize(buffers, state, pos);
    }

    @WrapOperation(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;"
            + "renderModel(Lnet/minecraft/client/resources/model/BakedModel;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/BlockPos;)V"),
            require = 0, remap = false)
    private void chaosLumen$renderModelInsideBlockContext(BlockRenderer renderer, BakedModel model, BlockState state,
            BlockPos pos, BlockPos origin, Operation<Void> renderModel) {
        LumenTerrainVertex.beginBlock(state, pos.getX(), pos.getY(), pos.getZ());
        try {
            renderModel.call(renderer, model, state, pos, origin);
        } finally {
            LumenTerrainVertex.endBlock();
        }
    }

    @WrapOperation(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/FluidRenderer;"
            + "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
            + "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;"
            + "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;)V"),
            require = 0, remap = false)
    private void chaosLumen$renderFluidInsideBlockContext(FluidRenderer renderer, LevelSlice slice, BlockState state,
            FluidState fluid, BlockPos pos, BlockPos offset, TranslucentGeometryCollector collector,
            ChunkBuildBuffers buffers, Operation<Void> renderFluid) {
        LumenTerrainVertex.beginFluid(state, fluid, pos.getX(), pos.getY(), pos.getZ());
        try {
            renderFluid.call(renderer, slice, state, fluid, pos, offset, collector, buffers);
        } finally {
            LumenTerrainVertex.endBlock();
        }
    }
}
//#endif
