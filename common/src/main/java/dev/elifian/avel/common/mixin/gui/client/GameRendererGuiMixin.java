//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.gui.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.gui.AvelLoadingBar;
import dev.elifian.avel.common.profiler.overlay.AvelProfilerOverlay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererGuiMixin {
//#if MC >= 1.21.1
    private static final String GUI_RENDER =
            "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;"
            + "Lnet/minecraft/client/DeltaTracker;)V";
//#else
    //$$ private static final String GUI_RENDER = "Lnet/minecraft/client/gui/Gui;" + "render(Lnet/minecraft/client/gui/GuiGraphics;F)V";
//#endif
    private static final String GUI_FLUSH = "Lnet/minecraft/client/gui/GuiGraphics;flush()V";

    @Inject(method = "render", at = @At(value = "INVOKE", target = GUI_RENDER, shift = At.Shift.AFTER))
    private void avel$drawProfilerOverlayOverHud(CallbackInfo ci, @Local GuiGraphics graphics) {
        AvelProfilerOverlay.draw(graphics);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = GUI_FLUSH))
    private void avel$drawLoadingBarOverEverything(CallbackInfo ci, @Local GuiGraphics graphics) {
        AvelLoadingBar.draw(graphics);
    }
}
