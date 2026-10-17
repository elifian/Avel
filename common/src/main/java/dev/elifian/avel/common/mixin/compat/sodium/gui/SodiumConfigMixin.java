//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.compat.sodium.config.AvelRowCheckbox;
import net.caffeinemc.mods.sodium.client.config.structure.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Config.class, remap = false)
abstract class SodiumConfigMixin {
    @Shadow
    public abstract void invalidateGlobalRebuildDependents();

    @ModifyReturnValue(method = "anyOptionChanged", at = @At("RETURN"))
    private boolean avel$countPendingCheckboxes(boolean hasChanged) {
        return hasChanged || AvelRowCheckbox.hasPendingChanges();
    }

    @Inject(method = "applyAllOptions", at = @At("HEAD"))
    private void avel$applyPendingCheckboxes(CallbackInfo ci) {
        AvelRowCheckbox.applyPendingChanges();
        this.invalidateGlobalRebuildDependents();
    }

    @Inject(method = "resetAllOptionsFromBindings", at = @At("HEAD"))
    private void avel$discardPendingCheckboxes(CallbackInfo ci) {
        AvelRowCheckbox.discardPendingChanges();
        this.invalidateGlobalRebuildDependents();
    }
}
//#endif
