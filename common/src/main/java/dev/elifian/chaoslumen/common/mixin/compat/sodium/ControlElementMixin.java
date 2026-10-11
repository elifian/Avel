//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumSliderPreview;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = ControlElement.class, remap = false)
abstract class ControlElementMixin {
    @ModifyArg(method = "render", remap = true, index = 5, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ControlElement;drawRect(Lnet/minecraft/client/gui/GuiGraphics;IIIII)V"))
    private int chaosLumen$translucentPreviewBackground(int color) {
        return LumenSodiumSliderPreview.backgroundColor((ControlElement) (Object) this, color);
    }
}
//#endif
