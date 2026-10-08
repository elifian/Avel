//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenPackButtonLabel;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalButtonOption;
import net.caffeinemc.mods.sodium.client.gui.ColorTheme;
import net.caffeinemc.mods.sodium.client.gui.options.control.AbstractOptionList;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.caffeinemc.mods.sodium.client.util.Dim2i;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control.ExternalButtonControl$ExternalButtonControlElement",
        remap = false)
abstract class ExternalButtonControlElementMixin extends ControlElement {
    @Shadow
    @Final
    private ExternalButtonOption option;

    ExternalButtonControlElementMixin(AbstractOptionList list, Dim2i dim, ColorTheme theme) {
        super(list, dim, theme);
    }

    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ExternalButtonControl;formatExternalButtonText"),
            require = 0, remap = false)
    private Component chaosLumen$showCurrentPackOnPackPickerButton(Component sodiumButtonText) {
        if (this.option.getCurrentScreenConsumer() != LumenSodiumConfigEntryPoint.OPEN_PACK_PICKER) {
            return sodiumButtonText;
        }
        return LumenPackButtonLabel.currentPackWithArrow(this.font, this.getDimensions().width(), this.theme.theme);
    }
}
//#endif
