//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.gui.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.gui.AvelLoadingBar;
import dev.elifian.avel.common.profiler.overlay.AvelProfilerOverlay;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiOverlayMixin {
    private static final String APPLY_CURSOR = "Lnet/minecraft/client/gui/GuiGraphics;applyCursor(Lcom/mojang/blaze3d/platform/Window;)V";

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = APPLY_CURSOR))
    private void avel$drawOverlaysOverEverything(CallbackInfo ci, @Local GuiGraphics graphics) {
        AvelProfilerOverlay.draw(graphics);
        AvelLoadingBar.draw(graphics);
    }
}
