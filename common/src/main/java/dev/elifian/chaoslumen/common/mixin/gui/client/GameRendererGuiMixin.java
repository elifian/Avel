package dev.elifian.chaoslumen.common.mixin.gui.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.chaoslumen.common.gui.LumenLoadingBar;
import dev.elifian.chaoslumen.common.profiler.overlay.LumenProfilerOverlay;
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
    //$$ private static final String GUI_RENDER = "Lnet/minecraft/client/gui/Gui;"
            //$$ + "render(Lnet/minecraft/client/gui/GuiGraphics;F)V";
//#endif
    private static final String GUI_FLUSH = "Lnet/minecraft/client/gui/GuiGraphics;flush()V";

    @Inject(method = "render", at = @At(value = "INVOKE", target = GUI_RENDER, shift = At.Shift.AFTER))
    private void chaoslumen$drawProfilerOverlayOverHud(CallbackInfo ci, @Local GuiGraphics graphics) {
        LumenProfilerOverlay.draw(graphics);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = GUI_FLUSH))
    private void chaoslumen$drawLoadingBarOverEverything(CallbackInfo ci, @Local GuiGraphics graphics) {
        LumenLoadingBar.draw(graphics);
    }
}
