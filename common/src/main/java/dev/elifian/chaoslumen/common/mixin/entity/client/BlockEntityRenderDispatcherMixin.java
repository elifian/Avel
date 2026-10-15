package dev.elifian.chaoslumen.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void chaoslumen$beginBlockEntity(BlockEntity blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, CallbackInfo ci) {
        LumenMaterialIds.beginBlockEntity(blockEntity);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void chaoslumen$endBlockEntity(CallbackInfo ci) {
        LumenMaterialIds.endBlockEntity();
    }
}
