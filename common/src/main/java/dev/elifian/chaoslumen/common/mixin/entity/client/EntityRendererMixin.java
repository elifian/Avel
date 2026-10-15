package dev.elifian.chaoslumen.common.mixin.entity.client;

import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "renderNameTag", at = @At("HEAD"))
    private void chaoslumen$beginNameTag(CallbackInfo ci) {
        LumenMaterialIds.beginNameTag();
    }

    @Inject(method = "renderNameTag", at = @At("RETURN"))
    private void chaoslumen$endNameTag(CallbackInfo ci) {
        LumenMaterialIds.endSpecialEntity();
    }
}
