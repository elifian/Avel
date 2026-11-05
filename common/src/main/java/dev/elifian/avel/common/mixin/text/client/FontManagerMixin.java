//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.text.client;

import dev.elifian.avel.common.world.text.AvelTextMeshCache;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
    @Inject(method = "apply(Lnet/minecraft/client/gui/font/FontManager$Preparation;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"))
    private void avel$clearTextMeshesOnReload(CallbackInfo ci) {
        AvelTextMeshCache.clear();
    }

    @Inject(method = "updateOptions", at = @At("TAIL"))
    private void avel$clearTextMeshesOnOptions(Options options, CallbackInfo ci) {
        AvelTextMeshCache.clear();
    }
}
