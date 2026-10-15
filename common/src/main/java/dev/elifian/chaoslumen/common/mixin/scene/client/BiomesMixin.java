package dev.elifian.chaoslumen.common.mixin.scene.client;

import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenBiomeScope;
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
    private static void chaoslumen$registerVanillaId(String name, CallbackInfoReturnable<ResourceKey<Biome>> cir) {
        LumenBiomeScope.registerVanilla(cir.getReturnValue());
    }
}
