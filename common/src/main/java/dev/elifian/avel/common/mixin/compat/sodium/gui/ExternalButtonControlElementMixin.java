//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.compat.sodium.config.AvelPackButtonLabel;
import dev.elifian.avel.common.compat.sodium.config.AvelRowCheckbox;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumConfigEntryPoint;
import dev.elifian.avel.common.compat.sodium.config.AvelVideoMemoryLabel;
import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalButtonOption;
import net.caffeinemc.mods.sodium.client.gui.ColorTheme;
import net.caffeinemc.mods.sodium.client.gui.options.control.AbstractOptionList;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.caffeinemc.mods.sodium.client.util.Dim2i;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control."
        + "ExternalButtonControl$ExternalButtonControlElement",
        remap = false)
abstract class ExternalButtonControlElementMixin extends ControlElement {
    @Shadow
    @Final
    private ExternalButtonOption option;

    ExternalButtonControlElementMixin(AbstractOptionList list, Dim2i dim, ColorTheme theme) {
        super(list, dim, theme);
    }

    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ExternalButtonControl;"
            + "formatExternalButtonText"),
            require = 0, remap = false)
    private Component avel$labelAvelButtons(Component sodiumButtonText) {
        if (this.option.getCurrentScreenConsumer() == AvelSodiumConfigEntryPoint.SHOW_VIDEO_MEMORY) {
            return AvelVideoMemoryLabel.current();
        }
        if (this.option.getCurrentScreenConsumer() == AvelSodiumConfigEntryPoint.OPEN_COLOR_CALIBRATION) {
            return AvelSodiumConfigEntryPoint.calibrationButtonText(sodiumButtonText);
        }
        if (this.option.getCurrentScreenConsumer() != AvelSodiumConfigEntryPoint.OPEN_PACK_PICKER) {
            return sodiumButtonText;
        }
        return AvelPackButtonLabel.currentPackWithArrow(this.font, this.getDimensions().width(), this.theme.theme);
    }

    @ModifyArg(method = "render", remap = true, index = 2, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
            + "ExternalButtonControl$ExternalButtonControlElement;"
            + "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/Component;III)V"))
    private int avel$makeRoomForCheckbox(int x) {
        return AvelRowCheckbox.isShaderPackRow(this.option) ? x - AvelRowCheckbox.SPACE : x;
    }

    @Inject(method = "render", remap = true, at = @At("TAIL"))
    private void avel$drawShadersCheckbox(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        if (AvelRowCheckbox.isShaderPackRow(this.option)) {
            AvelRowCheckbox.draw(graphics, this, AvelVideoSettings.get().areShadersEnabled(), this.option.isEnabled(),
                    this.theme.theme);
        }
    }

    @Inject(method = "mouseClicked", remap = true, at = @At("HEAD"), cancellable = true)
    private void avel$toggleShaders(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && AvelRowCheckbox.isShaderPackRow(this.option)
                && this.option.isEnabled() && AvelRowCheckbox.isOver(this, mouseX, mouseY)) {
            AvelVideoSettings.get().toggleShaders();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", remap = true, at = @At("HEAD"), cancellable = true)
    private void avel$toggleShadersWithSpace(int keyCode, int scanCode, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        if (keyCode == GLFW.GLFW_KEY_SPACE && this.isFocused() && AvelRowCheckbox.isShaderPackRow(this.option)
                && this.option.isEnabled()) {
            AvelVideoSettings.get().toggleShaders();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }
}
//#endif
