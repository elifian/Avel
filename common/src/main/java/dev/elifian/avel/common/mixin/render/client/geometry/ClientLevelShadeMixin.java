package dev.elifian.avel.common.mixin.render.client.geometry;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 26.3
//$$ import net.minecraft.world.level.CardinalLighting;
//$$ import org.spongepowered.asm.mixin.Unique;
//#else
import net.minecraft.core.Direction;
//#endif

@Mixin(ClientLevel.class)
abstract class ClientLevelShadeMixin {
//#if MC >= 26.3
    //$$ @Unique
    //$$ private static CardinalLighting avel$flatLighting;
//$$
    //$$ @ModifyReturnValue(method = "cardinalLighting", at = @At("RETURN"))
    //$$ private CardinalLighting avel$dropDirectionalShading(CardinalLighting lighting) {
        //$$ if (AvelWorld.hasDirectionalShading()) return lighting;
        //$$ CardinalLighting flat = avel$flatLighting;
        //$$ float up = lighting.up();
        //$$ if (flat == null || flat.up() != up) {
            //$$ flat = new CardinalLighting(up, up, up, up, up, up);
            //$$ avel$flatLighting = flat;
        //$$ }
        //$$ return flat;
    //$$ }
//#else
    @ModifyReturnValue(method = "getShade(Lnet/minecraft/core/Direction;Z)F", at = @At("RETURN"))
    private float avel$dropDirectionalShading(float shade, Direction direction, boolean shaded) {
        if (!shaded || AvelWorld.hasDirectionalShading()) return shade;
        return ((ClientLevel) (Object) this).getShade(direction, false);
    }
//#endif
}
