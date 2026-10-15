package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.elifian.chaoslumen.common.world.terrain.LumenVanillaBlockVertex;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockRenderDispatcher.class)
abstract class BlockRenderDispatcherMixin {
    private static final String RENDER_BATCHED = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Z"
            + "Lnet/minecraft/util/RandomSource;";
//#if MC >= 1.21.1
    private static final String LOADER_RENDER_BATCHED = RENDER_BATCHED
            + "Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V";
//#else
    //$$ private static final String LOADER_RENDER_BATCHED = RENDER_BATCHED
            //$$ + "Lnet/minecraftforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V";
//#endif

    @Inject(method = "renderLiquid", at = @At("HEAD"))
    private void chaosLumen$beginFluidContext(BlockPos pos, BlockAndTintGetter level, VertexConsumer consumer,
            BlockState state, FluidState fluid, CallbackInfo ci) {
        LumenVanillaBlockVertex.beginFluidContext(state, fluid, pos);
    }

    @Inject(method = RENDER_BATCHED + ")V", at = @At("HEAD"), require = 0)
    private void chaosLumen$beginBlockContext(CallbackInfo ci, @Local(argsOnly = true) BlockState state,
            @Local(argsOnly = true) BlockPos pos) {
        LumenVanillaBlockVertex.beginBlockContext(state, pos);
    }

    @Inject(method = LOADER_RENDER_BATCHED, at = @At("HEAD"), require = 0, remap = false)
    private void chaosLumen$beginLoaderBlockContext(CallbackInfo ci, @Local(argsOnly = true) BlockState state,
            @Local(argsOnly = true) BlockPos pos) {
        LumenVanillaBlockVertex.beginBlockContext(state, pos);
    }
}
