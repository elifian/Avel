//#file-if MC < 26.3
package dev.elifian.avel.common.world.render;

import java.util.Map;
import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;

public interface AvelParticleQueues {
    Map<ParticleRenderType, Queue<Particle>> avel$particlesByRenderType();
}
