package dev.elifian.avel.common.mixin.entity.client;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "renderNameTag", at = @At("HEAD"))
    private void avel$beginNameTag(CallbackInfo ci) {
        AvelMaterialIds.beginNameTag();
    }

    @Inject(method = "renderNameTag", at = @At("RETURN"))
    private void avel$endNameTag(CallbackInfo ci) {
        AvelMaterialIds.endSpecialEntity();
    }
}
