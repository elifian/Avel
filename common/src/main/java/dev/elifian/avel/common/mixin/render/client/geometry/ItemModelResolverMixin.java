//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.geometry;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.runtime.material.id.AvelSubmitIds;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
    @Inject(method = "updateForTopItem", at = @At("RETURN"))
    private void avel$rememberItem(CallbackInfo ci, @Local(argsOnly = true) ItemStackRenderState output, @Local(argsOnly = true) ItemStack item) {
        if (!item.isEmpty()) ((AvelSubmitIds.RenderedItem) output).avel$setItem(item.getItem());
    }
}
