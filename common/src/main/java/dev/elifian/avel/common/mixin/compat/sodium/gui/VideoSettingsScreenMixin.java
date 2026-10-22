//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import dev.elifian.avel.common.compat.sodium.config.AvelSodiumSliderPreview;
import net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VideoSettingsScreen.class, remap = false)
abstract class VideoSettingsScreenMixin {
//#if MC >= 26.3
    //$$ @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, remap = true)
//#else
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, remap = true)
//#endif
    private void avel$showOnlyHeldPreviewSlider(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (AvelSodiumSliderPreview.renderHeldSliderOnly(graphics, mouseX, mouseY, delta)) ci.cancel();
    }

    @Inject(method = "onClose", at = @At("HEAD"), remap = true)
    private void avel$endPreviewOnClose(CallbackInfo ci) {
        AvelSodiumSliderPreview.release();
    }
}
//#endif
