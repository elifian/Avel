package dev.elifian.chaoslumen.common.world.render;

import java.util.Map;
import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;

public interface LumenParticleQueues {
    Map<ParticleRenderType, Queue<Particle>> chaoslumen$particlesByRenderType();
}
