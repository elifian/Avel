package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.api.particle.AvelParticleControl;
import dev.elifian.avel.common.api.particle.AvelParticleFlags;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
//#if MC >= 26.3
//$$ import net.minecraft.client.particle.SingleQuadParticle;
//#else
import net.minecraft.client.particle.ParticleRenderType;
//#endif

public final class AvelParticleControlImpl implements AvelParticleControl {
    //#if MC >= 26.3
    //$$ private final Map<SingleQuadParticle.Layer, AvelParticleFlags> flagsByRenderType = new ConcurrentHashMap<>();
    //#else
    private final Map<ParticleRenderType, AvelParticleFlags> flagsByRenderType = new ConcurrentHashMap<>();
    //#endif
    private final Runnable onFirstShadowCaster;
    private volatile boolean hasShadowCasters;

    public AvelParticleControlImpl(Runnable onFirstShadowCaster) {
        this.onFirstShadowCaster = onFirstShadowCaster;
    }

    @Override
    //#if MC >= 26.3
    //$$ public void setFlags(SingleQuadParticle.Layer renderType, AvelParticleFlags flags) {
    //#else
    public void setFlags(ParticleRenderType renderType, AvelParticleFlags flags) {
    //#endif
        Objects.requireNonNull(renderType, "renderType");
        if (Objects.requireNonNull(flags, "flags").isDefault()) {
            this.flagsByRenderType.remove(renderType);
            return;
        }
        this.flagsByRenderType.put(renderType, flags);
        if (flags.castsShadow() && !this.hasShadowCasters) {
            this.hasShadowCasters = true;
            this.onFirstShadowCaster.run();
        }
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public AvelParticleFlags flags(SingleQuadParticle.Layer renderType) {
        //$$ return renderType == null ? AvelParticleFlags.NONE : this.flagsByRenderType.getOrDefault(renderType, AvelParticleFlags.NONE);
    //$$ }
    //#else
    @Override
    public AvelParticleFlags flags(ParticleRenderType renderType) {
        return renderType == null ? AvelParticleFlags.NONE : this.flagsByRenderType.getOrDefault(renderType, AvelParticleFlags.NONE);
    }
    //#endif
}
