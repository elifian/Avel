package dev.elifian.avel.common.mixin.entity.client;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.world.AvelWorld;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {

    @Inject(method = NAME_TAG, at = @At("HEAD"), cancellable = true)
    private void avel$beginNameTag(CallbackInfo ci) {
        if (AvelWorld.isInstalled() && AvelWorld.runtime().isRenderingShadow()) {
            ci.cancel();
            return;
        }
        AvelMaterialIds.beginNameTag();
    }

    @Inject(method = NAME_TAG, at = @At("RETURN"))
    private void avel$endNameTag(CallbackInfo ci) {
        AvelMaterialIds.endSpecialEntity();
    }

//#if MC >= 26.3
    //$$ private static final String NAME_TAG = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V";
//#else
    private static final String NAME_TAG = "renderNameTag";
//#endif
}
