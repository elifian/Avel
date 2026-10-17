package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.world.hook.AvelOverlayHooks;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void avel$hideVignetteForPack(CallbackInfo ci) {
        if (!AvelOverlayHooks.shouldDrawVignette()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void avel$hidePortalOverlayForPack(CallbackInfo ci) {
        if (!AvelOverlayHooks.shouldDrawPortalOverlay()) {
            ci.cancel();
        }
    }
}
