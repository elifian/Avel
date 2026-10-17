package dev.elifian.avel.common.mixin.render.client.geometry;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.world.AvelWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class ClientLevelShadeMixin {
    @ModifyReturnValue(method = "getShade(Lnet/minecraft/core/Direction;Z)F", at = @At("RETURN"))
    private float avel$dropDirectionalShading(float shade, Direction direction, boolean shaded) {
        if (!shaded || AvelWorld.hasDirectionalShading()) {
            return shade;
        }
        return ((ClientLevel) (Object) this).getShade(direction, false);
    }
}
