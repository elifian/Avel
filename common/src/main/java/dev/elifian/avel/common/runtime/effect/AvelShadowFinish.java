package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;

/**
 * Mip chains of the shadow textures the pack mipmaps, the effect of {@code AvelIrisGraphImporter.SHADOW_FINISH} after
 * all casters. How the levels are sampled is the resource sampler's mip filter, which the importer sets from the pack's
 * mipmap filtering option.
 */
public final class AvelShadowFinish implements AvelGraphEffect {
    @Override
    public void run(AvelEffectContext context) {
        for (int access = 0; access < context.accessCount(); access++) {
            if (context.usage(access) == AvelGraphUsage.MIPMAP) context.executor().generateMipmaps(context.texture(access));
        }
    }

    @Override
    public void close() {
    }
}
