package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import java.util.List;

/** A graph program whose variants the shader warmup can build before the first frame asks for them. */
interface AvelWarmableProgram extends AvelGraphProgram {
    AvelPendingVariant passVariant(int elementSet);

    /** @param familyInjections injections of the key's family, the active selection or one the frame may switch to */
    AvelPendingVariant drawVariant(AvelDrawKey key, int elementSet, boolean isShadow, List<AvelShaderInjection> familyInjections);
}
