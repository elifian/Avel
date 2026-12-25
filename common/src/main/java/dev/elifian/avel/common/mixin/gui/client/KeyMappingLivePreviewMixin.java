package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.screen.AvelOptionsScreen;
import dev.elifian.avel.common.mixin.access.KeyMappingHeldAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.ToggleKeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({KeyMapping.class, ToggleKeyMapping.class})
public abstract class KeyMappingLivePreviewMixin {
    @Inject(method = "isDown", at = @At("RETURN"), cancellable = true, require = 0)
    private void avel$keepHeldInLivePreview(CallbackInfoReturnable<Boolean> cir) {
        if (((KeyMappingHeldAccessor) this).avel$isHeld() && AvelOptionsScreen.isLivePreviewOpen()) {
            cir.setReturnValue(true);
        }
    }
}
