package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.lang.AvelPackLang;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LanguageManager.class)
public abstract class LanguageManagerMixin {
    @Inject(method = "onResourceManagerReload", at = @At("TAIL"))
    private void avel$refreshPackOverlaysAfterResourceReload(ResourceManager resourceManager,
            CallbackInfo ci) {
        AvelPackLang.invalidate();
        AvelRuntimeManager.get().clientResourcesReloaded();
    }
}
