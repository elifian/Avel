//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SingleQuadParticle.class)
public interface SingleQuadParticleInvoker {
    @Invoker("getLayer")
    SingleQuadParticle.Layer avel$getLayer();
}
