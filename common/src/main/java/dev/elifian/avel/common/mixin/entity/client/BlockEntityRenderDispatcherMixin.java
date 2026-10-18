package dev.elifian.avel.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
//#endif
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
//$$ import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#endif

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
//#if MC >= 26.3
    //$$ @Inject(method = "tryExtractRenderState", at = @At("RETURN"))
    //$$ private void avel$extractBlockEntityIds(BlockEntity blockEntity, float partialTick, ModelFeatureRenderer.CrumblingOverlay breakProgress, boolean isGloballyRendered, CallbackInfoReturnable<BlockEntityRenderState> cir) {
        //$$ if (cir.getReturnValue() instanceof AvelSubmitIds.Carrier carrier) {
            //$$ AvelMaterialIds.extractBlockEntity(blockEntity, carrier.avel$drawIds());
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "submit", at = @At("HEAD"))
    //$$ private void avel$beginBlockEntity(BlockEntityRenderState state, PoseStack poseStack, MultiBufferSource submits, CameraRenderState camera, CallbackInfo ci) {
        //$$ AvelMaterialIds.beginBlockEntity(((AvelSubmitIds.Carrier) state).avel$drawIds());
    //$$ }
//#else
    @Inject(method = "render", at = @At("HEAD"))
    private void avel$beginBlockEntity(BlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers, CallbackInfo ci) {
        AvelMaterialIds.beginBlockEntity(blockEntity);
    }
//#endif

//#if MC >= 26.3
    //$$ @Inject(method = "submit", at = @At("RETURN"))
//#else
    @Inject(method = "render", at = @At("RETURN"))
//#endif
    private void avel$endBlockEntity(CallbackInfo ci) {
        AvelMaterialIds.endBlockEntity();
    }
}
