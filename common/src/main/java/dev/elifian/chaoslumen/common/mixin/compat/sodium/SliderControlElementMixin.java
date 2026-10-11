//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumSliderPreview;
import net.caffeinemc.mods.sodium.client.config.structure.IntegerOption;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control.SliderControl$SliderControlElement",
        remap = false)
abstract class SliderControlElementMixin {
    @Shadow
    @Final
    private IntegerOption option;

    @Shadow
    private boolean sliderHeld;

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

    private void chaosLumen$previewHeldValue() {
        if (this.sliderHeld) {
            LumenSodiumSliderPreview.hold((ControlElement) (Object) this,
                    ((SodiumOptionAccessor) (Object) this.option).chaosLumen$id(), this.option.getValidatedValue());
        }
    }
}
//#endif
