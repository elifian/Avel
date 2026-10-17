//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.compat.sodium.config.AvelRowCheckbox;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumConfigEntryPoint;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumSliderPreview;
import dev.elifian.avel.common.gui.AvelTextEffects;
import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import net.caffeinemc.mods.sodium.client.config.structure.IntegerOption;
import net.caffeinemc.mods.sodium.client.gui.ColorTheme;
import net.caffeinemc.mods.sodium.client.gui.options.control.AbstractOptionList;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.caffeinemc.mods.sodium.client.gui.widgets.AbstractWidget;
import net.caffeinemc.mods.sodium.client.util.Dim2i;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control.SliderControl$SliderControlElement",
        remap = false)
abstract class SliderControlElementMixin extends ControlElement {
    @Unique
    private static final Component avel$PROFILE_HINT = Component.translatable("avel.options.profile.hint");
    @Unique
    private static final int avel$HINT_GAP = 4;
    @Unique
    private static final int avel$HINT_COLOR = 0xFF9A9A9A;
    @Unique
    private static final int avel$FIRST_PROFILE = 1;

    @Shadow
    @Final
    private IntegerOption option;

    @Shadow
    private boolean sliderHeld;

    SliderControlElementMixin(AbstractOptionList list, Dim2i dim, ColorTheme theme) {
        super(list, dim, theme);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = true)
    private void avel$cycleProfileOnClick(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (!this.avel$isProfile() || !this.hovered || !this.option.isEnabled()) {
            return;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return;
        }
        int profileCount = AvelVideoSettings.get().profileCount();
        int current = this.option.getValidatedValue();
        int next;
        if (current < avel$FIRST_PROFILE) {
            next = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? avel$FIRST_PROFILE : profileCount;
        } else {
            int direction = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? 1 : -1;
            next = Math.floorMod(current - avel$FIRST_PROFILE + direction, profileCount)
                    + avel$FIRST_PROFILE;
        }
        this.playClickSound();
        this.option.modifyValue(next);
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = true)
    private void avel$flipRowCheckbox(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        AvelRowCheckbox.Toggle toggle = AvelRowCheckbox.sliderToggle(this.option);
        if (toggle != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && AvelRowCheckbox.isOver(this, mouseX, mouseY)) {
            toggle.flip();
            ((SodiumOptionAccessor) (Object) this.option).avel$state().invalidateGlobalRebuildDependents();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }

    @ModifyReturnValue(method = "getSliderX", at = @At("RETURN"))
    private int avel$makeRoomForCheckbox(int sliderX) {
        return AvelRowCheckbox.sliderToggle(this.option) != null ? sliderX - AvelRowCheckbox.SPACE : sliderX;
    }

    @Inject(method = "render", at = @At("RETURN"), remap = true)
    private void avel$drawRowCheckbox(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        AvelRowCheckbox.Toggle toggle = AvelRowCheckbox.sliderToggle(this.option);
        if (toggle != null) {
            AvelRowCheckbox.draw(graphics, this, toggle.isChecked(), true, this.theme.theme);
        }
    }

    @Inject(method = "mouseClicked", at = @At("RETURN"), remap = true)
    private void avel$previewOnGrab(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        this.avel$previewHeldValue();
    }

    @Inject(method = "setValue", at = @At("TAIL"))
    private void avel$previewOnDrag(double thumbPosition, CallbackInfo ci) {
        this.avel$previewHeldValue();
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), remap = true)
    private void avel$endPreviewOnRelease(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (this.sliderHeld) {
            AvelSodiumSliderPreview.release();
        }
    }

    @ModifyExpressionValue(method = "*", at = {
            @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
                    + "SliderControl$SliderControlElement;hovered:Z"),
            @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
                    + "SliderControl$SliderControlElement;isFocused()Z"),
            @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
                    + "SliderControl$SliderControlElement;method_25370()Z")}, require = 0)
    private boolean avel$hideProfileSlider(boolean isActive) {
        return isActive && !this.avel$isProfile();
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/SliderControl$SliderControlElement;"
            + "drawString"), require = 0)
    private void avel$drawProfileValue(@Coerce AbstractWidget widget, GuiGraphics graphics, Component text,
            int x, int y, int color, Operation<Void> drawString) {
        if (AvelTextEffects.isShaking(text)) {
            AvelTextEffects.drawShaking(graphics, this.font, text, x, y, color);
        } else {
            drawString.call(widget, graphics, text, x, y, color);
        }
        if (this.avel$isProfile() && this.hovered && this.option.isEnabled()) {
            int hintX = x - avel$HINT_GAP - this.font.width(avel$PROFILE_HINT);
            graphics.drawString(this.font, avel$PROFILE_HINT, hintX, y, avel$HINT_COLOR);
        }
    }

    @Unique
    private boolean avel$isProfile() {
        return AvelSodiumConfigEntryPoint.PROFILE_ID.equals(((SodiumOptionAccessor) (Object) this.option)
                .avel$id());
    }

    @Unique
    private void avel$previewHeldValue() {
        if (this.sliderHeld) {
            AvelSodiumSliderPreview.hold((ControlElement) (Object) this,
                    ((SodiumOptionAccessor) (Object) this.option).avel$id(), this.option.getValidatedValue());
        }
    }
}
//#endif
