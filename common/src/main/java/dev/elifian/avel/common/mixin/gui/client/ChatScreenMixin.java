package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.profiler.overlay.AvelProfilerOverlay;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
//#if MC >= 26.3
    //$$ private void avel$clickProfilerOverlay(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ int button = event.button();
//#else
    private void avel$clickProfilerOverlay(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
//#endif
        if (AvelProfilerOverlay.click(mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

//#if MC >= 1.21.1
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void avel$scrollProfilerOverlay(double mouseX, double mouseY, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (AvelProfilerOverlay.scroll(mouseX, mouseY, scrollY)) cir.setReturnValue(true);
    }
//#else
    //$$ @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    //$$ private void avel$scrollProfilerOverlay(double mouseX, double mouseY, double delta, CallbackInfoReturnable<Boolean> cir) {
        //$$ if (AvelProfilerOverlay.scroll(mouseX, mouseY, delta)) cir.setReturnValue(true);
    //$$ }
//#endif
}
