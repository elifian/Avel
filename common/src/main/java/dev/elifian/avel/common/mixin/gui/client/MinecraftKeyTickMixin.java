package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.AvelKeyActions;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftKeyTickMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void avel$handleAvelKeyPresses(CallbackInfo ci) {
        AvelKeyActions.handlePresses((Minecraft) (Object) this);
    }
}
