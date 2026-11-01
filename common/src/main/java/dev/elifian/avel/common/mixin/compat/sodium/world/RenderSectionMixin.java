package dev.elifian.avel.common.mixin.compat.sodium.world;

import dev.elifian.avel.common.compat.sodium.shadow.AvelSodiumShadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
//#endif

@Mixin(value = RenderSection.class, remap = false)
abstract class RenderSectionMixin {

    @Inject(method = "delete", at = @At("HEAD"), remap = false)
    private void avel$forgetShadowSectionsOnUnload(CallbackInfo ci) {
        AvelSodiumShadow.forgetSection((RenderSection) (Object) this);
    }

//#if MC >= 26.3
    //$$ @Inject(method = "setInfo", at = @At("HEAD"), remap = false)
    //$$ private void avel$forgetShadowSectionsOnRebuild(CallbackInfoReturnable<Integer> cir) {
        //$$ AvelSodiumShadow.forgetSection((RenderSection) (Object) this);
    //$$ }
//#elseif MC >= 1.21.1
    @Inject(method = "setInfo", at = @At("HEAD"), remap = false)
    private void avel$forgetShadowSectionsOnRebuild(CallbackInfoReturnable<Boolean> cir) {
        AvelSodiumShadow.forgetSection((RenderSection) (Object) this);
    }
//#else
    //$$ @Inject(method = "setInfo", at = @At("HEAD"), remap = false)
    //$$ private void avel$forgetShadowSectionsOnRebuild(CallbackInfo ci) {
        //$$ AvelSodiumShadow.forgetSection((RenderSection) (Object) this);
    //$$ }
//#endif
}
