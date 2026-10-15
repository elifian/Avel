package dev.elifian.chaoslumen.common.mixin.gui.client;

import dev.elifian.chaoslumen.common.profiler.overlay.LumenProfilerOverlay;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$clickProfilerOverlay(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (LumenProfilerOverlay.click(mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

//#if MC >= 1.21.1
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$scrollProfilerOverlay(double mouseX, double mouseY, double scrollX, double scrollY,
            CallbackInfoReturnable<Boolean> cir) {
        if (LumenProfilerOverlay.scroll(mouseX, mouseY, scrollY)) {
            cir.setReturnValue(true);
        }
    }
//#else
    //$$ @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    //$$ private void chaoslumen$scrollProfilerOverlay(double mouseX, double mouseY, double delta,
            //$$ CallbackInfoReturnable<Boolean> cir) {
        //$$ if (LumenProfilerOverlay.scroll(mouseX, mouseY, delta)) {
            //$$ cir.setReturnValue(true);
        //$$ }
    //$$ }
//#endif
}
