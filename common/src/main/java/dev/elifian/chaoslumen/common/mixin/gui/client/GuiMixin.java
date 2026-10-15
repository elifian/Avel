package dev.elifian.chaoslumen.common.mixin.gui.client;

import dev.elifian.chaoslumen.common.world.hook.LumenOverlayHooks;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$hideVignetteForPack(CallbackInfo ci) {
        if (!LumenOverlayHooks.shouldDrawVignette()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$hidePortalOverlayForPack(CallbackInfo ci) {
        if (!LumenOverlayHooks.shouldDrawPortalOverlay()) {
            ci.cancel();
        }
    }
}
