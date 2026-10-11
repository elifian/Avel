package dev.elifian.chaoslumen.common.mixin.render.client;

import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ClientLevel.class)
abstract class ClientLevelShadeMixin {
    @ModifyVariable(method = "getShade(Lnet/minecraft/core/Direction;Z)F", at = @At("HEAD"), argsOnly = true)
    private boolean chaosLumen$dropDirectionalShading(boolean shaded, Direction direction) {
        return shaded && LumenWorld.hasDirectionalShading();
    }
}
