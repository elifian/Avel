//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenRowCheckbox;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumSliderPreview;
import dev.elifian.chaoslumen.common.gui.LumenTextEffects;
import dev.elifian.chaoslumen.common.gui.option.LumenVideoSettings;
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
    private static final Component chaosLumen$PROFILE_HINT = Component.translatable("chaoslumen.options.profile.hint");
    @Unique
    private static final int chaosLumen$HINT_GAP = 4;
    @Unique
    private static final int chaosLumen$HINT_COLOR = 0xFF9A9A9A;
    @Unique
    private static final int chaosLumen$FIRST_PROFILE = 1;

    @Shadow
    @Final
    private IntegerOption option;

    @Shadow
    private boolean sliderHeld;

    SliderControlElementMixin(AbstractOptionList list, Dim2i dim, ColorTheme theme) {
        super(list, dim, theme);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = true)
    private void chaosLumen$cycleProfileOnClick(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (!this.chaosLumen$isProfile() || !this.hovered || !this.option.isEnabled()) {
            return;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return;
        }
        int profileCount = LumenVideoSettings.get().profileCount();
        int current = this.option.getValidatedValue();
        int next;
        if (current < chaosLumen$FIRST_PROFILE) {
            next = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? chaosLumen$FIRST_PROFILE : profileCount;
        } else {
            int direction = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? 1 : -1;
            next = Math.floorMod(current - chaosLumen$FIRST_PROFILE + direction, profileCount)
                    + chaosLumen$FIRST_PROFILE;
        }
        this.playClickSound();
        this.option.modifyValue(next);
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = true)
    private void chaosLumen$flipRowCheckbox(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        LumenRowCheckbox.Toggle toggle = LumenRowCheckbox.sliderToggle(this.option);
        if (toggle != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && LumenRowCheckbox.isOver(this, mouseX, mouseY)) {
            toggle.flip();
            ((SodiumOptionAccessor) (Object) this.option).chaosLumen$state().invalidateGlobalRebuildDependents();
            this.playClickSound();
            cir.setReturnValue(true);
        }
    }

    @ModifyReturnValue(method = "getSliderX", at = @At("RETURN"))
    private int chaosLumen$makeRoomForCheckbox(int sliderX) {
        return LumenRowCheckbox.sliderToggle(this.option) != null ? sliderX - LumenRowCheckbox.SPACE : sliderX;
    }

    @Inject(method = "render", at = @At("RETURN"), remap = true)
    private void chaosLumen$drawRowCheckbox(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        LumenRowCheckbox.Toggle toggle = LumenRowCheckbox.sliderToggle(this.option);
        if (toggle != null) {
            LumenRowCheckbox.draw(graphics, this, toggle.isChecked(), true, this.theme.theme);
        }
    }

    @Inject(method = "mouseClicked", at = @At("RETURN"), remap = true)
    private void chaosLumen$previewOnGrab(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        this.chaosLumen$previewHeldValue();
    }

    @Inject(method = "setValue", at = @At("TAIL"))
    private void chaosLumen$previewOnDrag(double thumbPosition, CallbackInfo ci) {
        this.chaosLumen$previewHeldValue();
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), remap = true)
    private void chaosLumen$endPreviewOnRelease(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (this.sliderHeld) {
            LumenSodiumSliderPreview.release();
        }
    }

    @ModifyExpressionValue(method = "*", at = {
            @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
                    + "SliderControl$SliderControlElement;hovered:Z"),
            @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
                    + "SliderControl$SliderControlElement;isFocused()Z"),
            @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/"
                    + "SliderControl$SliderControlElement;method_25370()Z")}, require = 0)
    private boolean chaosLumen$hideProfileSlider(boolean isActive) {
        return isActive && !this.chaosLumen$isProfile();
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/SliderControl$SliderControlElement;"
            + "drawString"), require = 0)
    private void chaosLumen$drawProfileValue(@Coerce AbstractWidget widget, GuiGraphics graphics, Component text,
            int x, int y, int color, Operation<Void> drawString) {
        if (LumenTextEffects.isShaking(text)) {
            LumenTextEffects.drawShaking(graphics, this.font, text, x, y, color);
        } else {
            drawString.call(widget, graphics, text, x, y, color);
        }
        if (this.chaosLumen$isProfile() && this.hovered && this.option.isEnabled()) {
            int hintX = x - chaosLumen$HINT_GAP - this.font.width(chaosLumen$PROFILE_HINT);
            graphics.drawString(this.font, chaosLumen$PROFILE_HINT, hintX, y, chaosLumen$HINT_COLOR);
        }
    }

    @Unique
    private boolean chaosLumen$isProfile() {
        return LumenSodiumConfigEntryPoint.PROFILE_ID.equals(((SodiumOptionAccessor) (Object) this.option)
                .chaosLumen$id());
    }

    @Unique
    private void chaosLumen$previewHeldValue() {
        if (this.sliderHeld) {
            LumenSodiumSliderPreview.hold((ControlElement) (Object) this,
                    ((SodiumOptionAccessor) (Object) this.option).chaosLumen$id(), this.option.getValidatedValue());
        }
    }
}
//#endif
