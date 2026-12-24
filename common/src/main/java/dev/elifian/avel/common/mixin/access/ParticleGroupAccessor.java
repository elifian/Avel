//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.access;

import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ParticleGroup.class)
public interface ParticleGroupAccessor<P extends Particle> {
    @Accessor("particles")
    Queue<P> avel$getParticles();
}
