//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenPackButtonLabel;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenRowCheckbox;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenVideoMemoryLabel;
import dev.elifian.chaoslumen.common.gui.option.LumenVideoSettings;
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
    private Component chaosLumen$labelLumenButtons(Component sodiumButtonText) {
        if (this.option.getCurrentScreenConsumer() == LumenSodiumConfigEntryPoint.SHOW_VIDEO_MEMORY) {
            return LumenVideoMemoryLabel.current();
        }
        if (this.option.getCurrentScreenConsumer() == LumenSodiumConfigEntryPoint.OPEN_COLOR_CALIBRATION) {
            return LumenSodiumConfigEntryPoint.calibrationButtonText(sodiumButtonText);
        }
        if (this.option.getCurrentScreenConsumer() != LumenSodiumConfigEntryPoint.OPEN_PACK_PICKER) {
            return sodiumButtonText;
        }
        return LumenPackButtonLabel.currentPackWithArrow(this.font, this.getDimensions().width(), this.theme.theme);
    }

    @ModifyArg(method = "render", remap = true, index = 2, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
            + "ExternalButtonControl$ExternalButtonControlElement;"
            + "drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/Component;III)V"))
    private int chaosLumen$makeRoomForCheckbox(int x) {
        return LumenRowCheckbox.isShaderPackRow(this.option) ? x - LumenRowCheckbox.SPACE : x;
    }

    @Inject(method = "render", remap = true, at = @At("TAIL"))
    private void chaosLumen$drawShadersCheckbox(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        if (LumenRowCheckbox.isShaderPackRow(this.option)) {
            LumenRowCheckbox.draw(graphics, this, LumenVideoSettings.get().areShadersEnabled(), this.option.isEnabled(),
                    this.theme.theme);
        }
    }

    @Inject(method = "mouseClicked", remap = true, at = @At("HEAD"), cancellable = true)
    private void chaosLumen$toggleShaders(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && LumenRowCheckbox.isShaderPackRow(this.option)
                && this.option.isEnabled() && LumenRowCheckbox.isOver(this, mouseX, mouseY)) {
            LumenVideoSettings.get().toggleShaders();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", remap = true, at = @At("HEAD"), cancellable = true)
    private void chaosLumen$toggleShadersWithSpace(int keyCode, int scanCode, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        if (keyCode == GLFW.GLFW_KEY_SPACE && this.isFocused() && LumenRowCheckbox.isShaderPackRow(this.option)
                && this.option.isEnabled()) {
            LumenVideoSettings.get().toggleShaders();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }
}
//#endif
