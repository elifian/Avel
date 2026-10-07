package dev.elifian.chaoslumen.common.runtime.control;

import dev.elifian.chaoslumen.common.api.particle.LumenParticleControl;
import dev.elifian.chaoslumen.common.api.particle.LumenParticleFlags;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.particle.ParticleRenderType;

public final class LumenParticleControlImpl implements LumenParticleControl {
    private final Map<ParticleRenderType, LumenParticleFlags> flagsByRenderType = new ConcurrentHashMap<>();
    private final Runnable onFirstShadowCaster;
    private volatile boolean hasShadowCasters;

    public LumenParticleControlImpl(Runnable onFirstShadowCaster) {
        this.onFirstShadowCaster = onFirstShadowCaster;
    }

    @Override
    public void setFlags(ParticleRenderType renderType, LumenParticleFlags flags) {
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
    public LumenParticleFlags flags(ParticleRenderType renderType) {
        return renderType == null ? LumenParticleFlags.NONE
                : this.flagsByRenderType.getOrDefault(renderType, LumenParticleFlags.NONE);
    }

    public boolean hasFlags() {
        return !this.flagsByRenderType.isEmpty();
    }
}
