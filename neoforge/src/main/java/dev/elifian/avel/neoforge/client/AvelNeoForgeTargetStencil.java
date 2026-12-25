//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.neoforge.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.frame.AvelTargetStencil;

public final class AvelNeoForgeTargetStencil implements AvelTargetStencil {
    @Override
    public void matchStencil(RenderTarget source, RenderTarget target) {
        if (source.isStencilEnabled() && !target.isStencilEnabled()) target.enableStencil();
    }
}
