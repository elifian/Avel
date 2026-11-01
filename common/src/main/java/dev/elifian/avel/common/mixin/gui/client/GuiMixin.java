package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.world.hook.AvelOverlayHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import net.minecraft.client.gui.Hud;
//#else
import net.minecraft.client.gui.Gui;
//#endif

//#if MC >= 26.3
//$$ @Mixin(Hud.class)
//#else
@Mixin(Gui.class)
//#endif
public abstract class GuiMixin {
//#if MC >= 26.3
    //$$ @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
//#else
    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
//#endif
    private void avel$hideVignetteForPack(CallbackInfo ci) {
        if (!AvelOverlayHooks.shouldDrawVignette()) ci.cancel();
    }

//#if MC >= 26.3
    //$$ @Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true)
//#else
    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
//#endif
    private void avel$hidePortalOverlayForPack(CallbackInfo ci) {
        if (!AvelOverlayHooks.shouldDrawPortalOverlay()) ci.cancel();
    }
}
