package dev.elifian.chaoslumen.common.runtime.pass;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenBlendTracker;

public final class LumenPassStates {
    private final LumenPassDirectives passDirectives;
    private final boolean supportsAttachmentBlends;
    private final ChaosGpuRenderState sharedDrawState = ChaosGpuRenderState.create();
    private final ChaosGpuRenderState sharedFullscreenState = overlayState(ChaosGpuBlend.OFF);
    private final LumenBlendTracker.SavedBlend blendBeforeDraw = new LumenBlendTracker.SavedBlend();
    private boolean isBlendBeforeDrawSaved;
    private boolean hasDrawChangedAttachmentBlends;

    LumenPassStates(LumenPassDirectives passDirectives, boolean supportsAttachmentBlends) {
        this.passDirectives = passDirectives;
        this.supportsAttachmentBlends = supportsAttachmentBlends;
    }

    public static ChaosGpuRenderState overlayState(ChaosGpuBlend blend) {
        return ChaosGpuRenderState.create().depthWrite(false).colorWrite(true).depthTest(ChaosGpuCompare.ALWAYS)
                .cullMode(ChaosGpuRenderState.CullMode.NONE).noScissor().blend(blend);
    }

    public static ChaosGpuBlend toGpuBlend(LumenPassDirectives.Blend blend) {
        if (blend == null) {
            return null;
        }
        if (!blend.isEnabled()) {
            return ChaosGpuBlend.OFF;
        }
        return new ChaosGpuBlend(toGpuFactor(blend.srcRgb()), toGpuFactor(blend.dstRgb()),
                toGpuFactor(blend.srcAlpha()), toGpuFactor(blend.dstAlpha()));
    }

    public ChaosGpuRenderState drawState(LumenProgram program, LumenProgram.Variant variant) {
        ChaosGpuRenderState state = variant.renderState();
        if (state == null) {
            state = createDrawState(program, variant);
        }
        if (state != this.sharedDrawState) {
            saveBlendBeforeDraw(variant);
            boolean keepsDrawBlendOnUnsetAttachments = program.blend() == null;
            if (keepsDrawBlendOnUnsetAttachments) {
                state.blend(LumenBlendTracker.current());
            }
        }
        return state;
    }

    public void restoreBlendBeforeDraw() {
        if (!this.isBlendBeforeDrawSaved) {
            return;
        }
        this.isBlendBeforeDrawSaved = false;
        LumenBlendTracker.restore(this.blendBeforeDraw, this.hasDrawChangedAttachmentBlends);
        this.hasDrawChangedAttachmentBlends = false;
    }

    ChaosGpuRenderState fullscreenState(LumenProgram program, LumenProgram.Variant variant, int width, int height) {
        ChaosGpuRenderState state = variant.renderState();
        if (state == null) {
            state = createFullscreenState(program, variant);
        }
        LumenPassDirectives.Scale scale = program.viewportScale();
        if (scale == null) {
            return state.viewport(0, 0, width, height);
        }
        return state.viewport(scaledExtent(width, scale.x()), scaledExtent(height, scale.y()),
                scaledExtent(width, scale.scale()), scaledExtent(height, scale.scale()));
    }

    ChaosGpuRenderState unblendedFullscreenState(int width, int height) {
        return this.sharedFullscreenState.viewport(0, 0, width, height);
    }

    private ChaosGpuRenderState createDrawState(LumenProgram program, LumenProgram.Variant variant) {
        ChaosGpuRenderState directives = ChaosGpuRenderState.create();
        boolean hasAttachmentBlends = applyAttachmentBlends(directives, program, variant);
        if (program.blend() != null) {
            directives.blend(program.blend());
        }
        boolean hasBlendDirectives = program.blend() != null || hasAttachmentBlends;
        ChaosGpuRenderState state = hasBlendDirectives ? directives : this.sharedDrawState;
        variant.cacheRenderState(state, hasAttachmentBlends);
        return state;
    }

    private ChaosGpuRenderState createFullscreenState(LumenProgram program, LumenProgram.Variant variant) {
        ChaosGpuBlend programBlend = program.blend() != null ? program.blend() : ChaosGpuBlend.OFF;
        ChaosGpuRenderState directives = overlayState(programBlend);
        boolean hasAttachmentBlends = applyAttachmentBlends(directives, program, variant);
        boolean hasBlendDirectives = program.blend() != null || hasAttachmentBlends;
        ChaosGpuRenderState state = hasBlendDirectives ? directives : this.sharedFullscreenState;
        variant.cacheRenderState(state, hasAttachmentBlends);
        return state;
    }

    private boolean applyAttachmentBlends(ChaosGpuRenderState state, LumenProgram program,
            LumenProgram.Variant variant) {
        if (!this.supportsAttachmentBlends) {
            return false;
        }
        LumenPassDirectives.Blend[] blends = this.passDirectives.attachmentBlends(program.stem(),
                variant.drawBuffers());
        if (blends == null) {
            return false;
        }
        for (int attachment = 0; attachment < blends.length; attachment++) {
            if (blends[attachment] != null) {
                state.blend(attachment, toGpuBlend(blends[attachment]));
            }
        }
        return true;
    }

    private void saveBlendBeforeDraw(LumenProgram.Variant variant) {
        if (!this.isBlendBeforeDrawSaved) {
            LumenBlendTracker.save(this.blendBeforeDraw);
            this.isBlendBeforeDrawSaved = true;
        }
        this.hasDrawChangedAttachmentBlends |= variant.hasAttachmentBlends();
    }

    private static int scaledExtent(int extent, float fraction) {
        return (int) (extent * fraction);
    }

    private static ChaosGpuBlend.Factor toGpuFactor(LumenPassDirectives.Factor factor) {
        return ChaosGpuBlend.Factor.valueOf(factor.name());
    }
}
