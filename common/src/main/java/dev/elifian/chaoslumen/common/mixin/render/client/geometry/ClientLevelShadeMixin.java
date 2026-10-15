package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class ClientLevelShadeMixin {
    @ModifyReturnValue(method = "getShade(Lnet/minecraft/core/Direction;Z)F", at = @At("RETURN"))
    private float chaosLumen$dropDirectionalShading(float shade, Direction direction, boolean shaded) {
        if (!shaded || LumenWorld.hasDirectionalShading()) {
            return shade;
        }
        return ((ClientLevel) (Object) this).getShade(direction, false);
    }
}
