//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.compat.sodium.config.AvelPackButtonLabel;
import dev.elifian.avel.common.compat.sodium.config.AvelRowCheckbox;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumConfigEntryPoint;
import dev.elifian.avel.common.gui.option.AvelVideoMemoryLabel;
import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalButtonOption;
import net.caffeinemc.mods.sodium.client.gui.ColorTheme;
import net.caffeinemc.mods.sodium.client.gui.options.control.AbstractOptionList;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.caffeinemc.mods.sodium.client.util.Dim2i;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control.ExternalButtonControl$ExternalButtonControlElement", remap = false)
abstract class ExternalButtonControlElementMixin extends ControlElement {
    @Shadow
    @Final
    private ExternalButtonOption option;

    ExternalButtonControlElementMixin(AbstractOptionList list, Dim2i dim, ColorTheme theme) {
        super(list, dim, theme);
    }

    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ExternalButtonControl;formatExternalButtonText"), require = 0, remap = false)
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

//#if MC >= 26.3
    //$$ @ModifyArg(method = "extractRenderState", remap = true, index = 2, at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ExternalButtonControl$ExternalButtonControlElement;drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/Component;III)V"))
//#else
    @ModifyArg(method = "render", remap = true, index = 2, at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/ExternalButtonControl$ExternalButtonControlElement;drawString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/Component;III)V"))
//#endif
    private int avel$makeRoomForCheckbox(int x) {
        return AvelRowCheckbox.isShaderPackRow(this.option) ? x - AvelRowCheckbox.SPACE : x;
    }

//#if MC >= 26.3
    //$$ @Inject(method = "extractRenderState", remap = true, at = @At("TAIL"))
//#else
    @Inject(method = "render", remap = true, at = @At("TAIL"))
//#endif
    private void avel$drawShadersCheckbox(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (AvelRowCheckbox.isShaderPackRow(this.option)) {
            AvelRowCheckbox.draw(graphics, AvelRowCheckbox.scrolledRow(this), AvelVideoSettings.get().areShadersEnabled(), this.option.isEnabled(), this.theme.theme);
        }
    }

    @Inject(method = "mouseClicked", remap = true, at = @At("HEAD"), cancellable = true)
//#if MC >= 26.3
    //$$ private void avel$toggleShaders(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ int button = event.button();
//#else
    private void avel$toggleShaders(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
//#endif
        boolean isOverCheckbox = AvelRowCheckbox.isShaderPackRow(this.option) && this.option.isEnabled() && AvelRowCheckbox.isOver(AvelRowCheckbox.scrolledRow(this), mouseX, mouseY);
        if (button == InputConstants.MOUSE_BUTTON_LEFT && isOverCheckbox) {
            AvelVideoSettings.get().toggleShaders();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", remap = true, at = @At("HEAD"), cancellable = true)
//#if MC >= 26.3
    //$$ private void avel$toggleShadersWithSpace(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        //$$ int keyCode = event.key();
//#else
    private void avel$toggleShadersWithSpace(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
//#endif
        boolean isShaderPackToggle = AvelRowCheckbox.isShaderPackRow(this.option) && this.option.isEnabled();
        if (keyCode == InputConstants.KEY_SPACE && this.isFocused() && isShaderPackToggle) {
            AvelVideoSettings.get().toggleShaders();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }
}
