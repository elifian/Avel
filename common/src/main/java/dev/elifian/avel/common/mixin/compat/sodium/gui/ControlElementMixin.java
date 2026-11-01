//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumSliderPreview;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ControlElement.class, remap = false)
abstract class ControlElementMixin {
//#if MC >= 26.3
    //$$ @WrapOperation(method = "extractRenderState", remap = true, at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ControlElement;drawRect(Lnet/minecraft/client/gui/GuiGraphics;IIIII)V"))
//#else
    @WrapOperation(method = "render", remap = true, at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ControlElement;drawRect(Lnet/minecraft/client/gui/GuiGraphics;IIIII)V"))
//#endif
    private void avel$translucentPreviewBackground(ControlElement element, GuiGraphics graphics, int x1, int y1, int x2, int y2, int color, Operation<Void> drawRect) {
        drawRect.call(element, graphics, x1, y1, x2, y2, AvelSodiumSliderPreview.backgroundColor(element, color));
    }
}
