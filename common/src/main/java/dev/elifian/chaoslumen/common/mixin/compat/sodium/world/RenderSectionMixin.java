package dev.elifian.chaoslumen.common.mixin.compat.sodium.world;

import dev.elifian.chaoslumen.common.compat.sodium.shadow.LumenSodiumShadow;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderSection.class, remap = false)
abstract class RenderSectionMixin {
//#if MC >= 1.21.1
    @Inject(method = "setInfo", at = @At("HEAD"), remap = false)
    private void chaosLumen$forgetShadowSectionsOnRebuild(CallbackInfoReturnable<Boolean> cir) {
        LumenSodiumShadow.forgetVisibleSections();
    }
//#else
    //$$ @Inject(method = "setInfo", at = @At("HEAD"), remap = false)
    //$$ private void chaosLumen$forgetShadowSectionsOnRebuild(CallbackInfo ci) {
        //$$ LumenSodiumShadow.forgetVisibleSections();
    //$$ }
//#endif

    @Inject(method = "delete", at = @At("HEAD"), remap = false)
    private void chaosLumen$forgetShadowSectionsOnUnload(CallbackInfo ci) {
        LumenSodiumShadow.forgetVisibleSections();
    }
}
