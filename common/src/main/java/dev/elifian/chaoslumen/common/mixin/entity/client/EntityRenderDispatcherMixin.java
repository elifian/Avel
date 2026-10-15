package dev.elifian.chaoslumen.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import dev.elifian.chaoslumen.common.world.LumenWorld;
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
    private void chaoslumen$beginEntity(Entity entity, double x, double y, double z, float yaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        LumenMaterialIds.beginEntity(entity, partialTick);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void chaoslumen$endEntity(CallbackInfo ci) {
        LumenMaterialIds.endEntity();
    }

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void chaoslumen$replaceBlobShadowWithPackShadows(CallbackInfo ci) {
        if (!LumenWorld.runtime().shouldDrawVanillaEntityShadows()) {
            ci.cancel();
            return;
        }
        LumenMaterialIds.beginShadow();
    }

    @Inject(method = "renderShadow", at = @At("RETURN"))
    private static void chaoslumen$endShadow(CallbackInfo ci) {
        LumenMaterialIds.endSpecialEntity();
    }

    @Inject(method = "renderFlame", at = @At("HEAD"))
    private void chaoslumen$beginFlame(CallbackInfo ci) {
        LumenMaterialIds.beginFlame();
    }

    @Inject(method = "renderFlame", at = @At("RETURN"))
    private void chaoslumen$endFlame(CallbackInfo ci) {
        LumenMaterialIds.endSpecialEntity();
    }
}
