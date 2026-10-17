package dev.elifian.avel.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.world.AvelWorld;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void avel$beginEntity(Entity entity, double x, double y, double z, float yaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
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
