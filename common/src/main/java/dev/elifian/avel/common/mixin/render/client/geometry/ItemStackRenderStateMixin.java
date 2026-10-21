//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.geometry;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements AvelSubmitIds.RenderedItem {
    @Unique
    private Item avel$item;

    @Override
    public Item avel$item() {
        return this.avel$item;
    }

    @Override
    public void avel$setItem(Item item) {
        this.avel$item = item;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void avel$forgetItem(CallbackInfo ci) {
        this.avel$item = null;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void avel$beginItem(CallbackInfo ci) {
        AvelMaterialIds.beginItem(this.avel$item);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void avel$endItem(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
}
