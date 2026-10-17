package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.AvelKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.apache.commons.lang3.ArrayUtils;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Options.class)
public abstract class OptionsKeyMappingsMixin {
    @Mutable
    @Final
    @Shadow
    public KeyMapping[] keyMappings;

    @Inject(method = "load()V", at = @At("HEAD"))
    private void avel$registerKeysBeforeSavedBindingsLoad(CallbackInfo ci) {
        for (KeyMapping key : AvelKeys.ALL) {
            if (!ArrayUtils.contains(this.keyMappings, key)) {
                this.keyMappings = ArrayUtils.add(this.keyMappings, key);
            }
        }
    }
}
