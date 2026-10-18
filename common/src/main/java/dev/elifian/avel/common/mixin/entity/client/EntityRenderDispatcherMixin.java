package dev.elifian.avel.common.mixin.entity.client;

//#if MC >= 26.3
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//#endif
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
//#endif
import dev.elifian.avel.common.world.AvelWorld;
//#if MC >= 26.3
//$$ import java.util.List;
//#endif
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.entity.state.EntityRenderState;
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif
import net.minecraft.world.entity.Entity;
//#if MC >= 26.3
//$$ import org.joml.Quaternionf;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#endif

//#if MC >= 26.3
//$$ @Mixin(EntityRenderDispatcher.class)
//$$ public abstract class EntityRenderDispatcherMixin {
    //$$ private static final String SUBMIT_SHADOW = "Lnet/minecraft/client/renderer/MultiBufferSource;" + "submitShadow(Lcom/mojang/blaze3d/vertex/PoseStack;FLjava/util/List;)V";
    //$$ private static final String SUBMIT_FLAME = "Lnet/minecraft/client/renderer/MultiBufferSource;" + "submitFlame(Lcom/mojang/blaze3d/vertex/PoseStack;" + "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lorg/joml/Quaternionf;)V";
//$$
    //$$ @Inject(method = "extractEntity", at = @At("RETURN"))
    //$$ private void avel$extractEntityIds(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        //$$ AvelMaterialIds.extractEntity(entity, partialTick, ((AvelSubmitIds.Carrier) cir.getReturnValue()).avel$drawIds());
    //$$ }
//$$
    //$$ @Inject(method = "submit", at = @At("HEAD"))
    //$$ private void avel$beginEntity(EntityRenderState renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack, MultiBufferSource submits, CallbackInfo ci) {
        //$$ AvelMaterialIds.beginEntity(((AvelSubmitIds.Carrier) renderState).avel$drawIds());
    //$$ }
//$$
    //$$ @Inject(method = "submit", at = @At("RETURN"))
    //$$ private void avel$endEntity(CallbackInfo ci) {
        //$$ AvelMaterialIds.endEntity();
    //$$ }
//$$
    //$$ @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = SUBMIT_SHADOW))
    //$$ private void avel$replaceBlobShadowWithPackShadows(MultiBufferSource submits, PoseStack poseStack, float radius, List<?> pieces, Operation<Void> original) {
        //$$ if (!AvelWorld.runtime().shouldDrawVanillaEntityShadows()) return;
        //$$ AvelMaterialIds.beginShadow();
        //$$ original.call(submits, poseStack, radius, pieces);
        //$$ AvelMaterialIds.endSpecialEntity();
    //$$ }
//$$
    //$$ @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = SUBMIT_FLAME))
    //$$ private void avel$tagFlame(MultiBufferSource submits, PoseStack poseStack, EntityRenderState renderState, Quaternionf rotation, Operation<Void> original) {
        //$$ AvelMaterialIds.beginFlame();
        //$$ original.call(submits, poseStack, renderState, rotation);
        //$$ AvelMaterialIds.endSpecialEntity();
    //$$ }
//$$ }
//#else
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void avel$beginEntity(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        AvelMaterialIds.beginEntity(entity, partialTick);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void avel$endEntity(CallbackInfo ci) {
        AvelMaterialIds.endEntity();
    }

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void avel$replaceBlobShadowWithPackShadows(CallbackInfo ci) {
        if (!AvelWorld.runtime().shouldDrawVanillaEntityShadows()) {
            ci.cancel();
            return;
        }
        AvelMaterialIds.beginShadow();
    }

    @Inject(method = "renderShadow", at = @At("RETURN"))
    private static void avel$endShadow(CallbackInfo ci) {
        AvelMaterialIds.endSpecialEntity();
    }

    @Inject(method = "renderFlame", at = @At("HEAD"))
    private void avel$beginFlame(CallbackInfo ci) {
        AvelMaterialIds.beginFlame();
    }

    @Inject(method = "renderFlame", at = @At("RETURN"))
    private void avel$endFlame(CallbackInfo ci) {
        AvelMaterialIds.endSpecialEntity();
    }
}
//#endif
