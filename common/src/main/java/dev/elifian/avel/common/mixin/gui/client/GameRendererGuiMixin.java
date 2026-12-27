//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.gui.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.gui.AvelLoadingBar;
import dev.elifian.avel.common.gui.profiler.AvelProfilerOverlay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererGuiMixin {
    private static final String GUI_FLUSH = "Lnet/minecraft/client/gui/GuiGraphics;flush()V";

    @Inject(method = "render", at = @At(value = "INVOKE", target = GUI_FLUSH))
    private void avel$drawOverlaysOverEverything(CallbackInfo ci, @Local GuiGraphics graphics) {
        AvelProfilerOverlay.draw(graphics);
        AvelLoadingBar.draw(graphics);
    }
}
