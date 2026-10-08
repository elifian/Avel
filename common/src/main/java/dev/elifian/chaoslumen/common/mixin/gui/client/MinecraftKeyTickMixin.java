package dev.elifian.chaoslumen.common.mixin.gui.client;

import dev.elifian.chaoslumen.common.gui.LumenKeyActions;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftKeyTickMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void chaoslumen$handleLumenKeyPresses(CallbackInfo ci) {
        LumenKeyActions.handlePresses((Minecraft) (Object) this);
    }
}
