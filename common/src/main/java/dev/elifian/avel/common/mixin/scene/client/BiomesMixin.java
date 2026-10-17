package dev.elifian.avel.common.mixin.scene.client;

import dev.elifian.avel.common.runtime.uniform.world.AvelBiomeScope;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biomes.class)
public abstract class BiomesMixin {
    @Inject(method = "register", at = @At("TAIL"))
    private static void avel$registerVanillaId(String name, CallbackInfoReturnable<ResourceKey<Biome>> cir) {
        AvelBiomeScope.registerVanilla(cir.getReturnValue());
    }
}
