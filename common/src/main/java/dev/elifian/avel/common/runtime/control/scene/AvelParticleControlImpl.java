package dev.elifian.avel.common.runtime.control.scene;

import dev.elifian.avel.common.api.particle.AvelParticleControl;
import dev.elifian.avel.common.api.particle.AvelParticleFlags;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.particle.ParticleRenderType;

public final class AvelParticleControlImpl implements AvelParticleControl {
    private final Map<ParticleRenderType, AvelParticleFlags> flagsByRenderType = new ConcurrentHashMap<>();
    private final Runnable onFirstShadowCaster;
    private volatile boolean hasShadowCasters;

    public AvelParticleControlImpl(Runnable onFirstShadowCaster) {
        this.onFirstShadowCaster = onFirstShadowCaster;
    }

    @Override
    public void setFlags(ParticleRenderType renderType, AvelParticleFlags flags) {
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

    @Override
    public AvelParticleFlags flags(ParticleRenderType renderType) {
        return renderType == null ? AvelParticleFlags.NONE
                : this.flagsByRenderType.getOrDefault(renderType, AvelParticleFlags.NONE);
    }
}
