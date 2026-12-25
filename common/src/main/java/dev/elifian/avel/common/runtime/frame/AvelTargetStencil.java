//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.pipeline.RenderTarget;

/** Gives a target the stencil buffer of another, so depth copies between them keep one depth format. */
public interface AvelTargetStencil {
    void matchStencil(RenderTarget source, RenderTarget target);

    final class Vanilla implements AvelTargetStencil {
        @Override
        public void matchStencil(RenderTarget source, RenderTarget target) {
        }
    }
}
