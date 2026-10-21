//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.weather;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class ClientLevelWeatherMixin {
    @WrapWithCondition(method = "tickWeatherEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;" + "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean avel$askRainSplash(ClientLevel level, ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
        return AvelSkyHooks.shouldSpawnWeatherParticles() && AvelRuntimeManager.get().events().rainSplash(level, particle, x, y, z);
    }
}
