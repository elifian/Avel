//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.gui;

import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumSliderPreview;
import net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VideoSettingsScreen.class, remap = false)
abstract class VideoSettingsScreenMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, remap = true)
    private void chaosLumen$showOnlyHeldPreviewSlider(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        if (LumenSodiumSliderPreview.renderHeldSliderOnly(graphics, mouseX, mouseY, delta)) {
            ci.cancel();
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"), remap = true)
    private void chaosLumen$endPreviewOnClose(CallbackInfo ci) {
        LumenSodiumSliderPreview.release();
    }
}
//#endif
