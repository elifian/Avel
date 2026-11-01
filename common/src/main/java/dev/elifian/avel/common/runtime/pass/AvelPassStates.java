package dev.elifian.avel.common.runtime.pass;

import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
//#endif

public final class AvelPassStates {
    private final AvelPassDirectives passDirectives;
    private final boolean supportsAttachmentBlends;
    private final ChaosGpuRenderState sharedDrawState = ChaosGpuRenderState.create();
    private final ChaosGpuRenderState sharedFullscreenState = overlayState(ChaosGpuBlend.OFF);

    AvelPassStates(AvelPassDirectives passDirectives, boolean supportsAttachmentBlends) {
        this.passDirectives = passDirectives;
        this.supportsAttachmentBlends = supportsAttachmentBlends;
    }

    public static ChaosGpuRenderState overlayState(ChaosGpuBlend blend) {
        return ChaosGpuRenderState.create()
                .depthWrite(false)
                .colorWrite(true)
                .depthTest(ChaosGpuCompare.ALWAYS)
                .cullMode(ChaosGpuRenderState.CullMode.NONE)
                .noScissor()
                .blend(blend);
    }

    public static ChaosGpuBlend toGpuBlend(AvelPassDirectives.Blend blend) {
        if (blend == null) return null;
        if (!blend.isEnabled()) return ChaosGpuBlend.OFF;
        return new ChaosGpuBlend(toGpuFactor(blend.srcRgb()), toGpuFactor(blend.dstRgb()), toGpuFactor(blend.srcAlpha()), toGpuFactor(blend.dstAlpha()));
    }

    public ChaosGpuRenderState drawState(AvelProgram program, AvelProgram.Variant variant) {
        ChaosGpuRenderState state = variant.renderState();
        if (state == null) state = createDrawState(program, variant);
        applyHostBlend(state, program, variant);
        return state;
    }

    ChaosGpuRenderState fullscreenState(AvelProgram program, AvelProgram.Variant variant, int width, int height) {
        ChaosGpuRenderState state = variant.renderState();
        if (state == null) state = createFullscreenState(program, variant);
        AvelPassDirectives.Scale scale = program.viewportScale();
        if (scale == null) return state.viewport(0, 0, width, height);
        return state.viewport(scaledExtent(width, scale.x()), scaledExtent(height, scale.y()), scaledExtent(width, scale.scale()), scaledExtent(height, scale.scale()));
    }

    ChaosGpuRenderState unblendedFullscreenState(int width, int height) {
        return this.sharedFullscreenState.viewport(0, 0, width, height);
    }

    private ChaosGpuRenderState createDrawState(AvelProgram program, AvelProgram.Variant variant) {
        ChaosGpuRenderState directives = ChaosGpuRenderState.create();
        boolean hasAttachmentBlends = applyAttachmentBlends(directives, program, variant);
        if (program.blend() != null) directives.blend(program.blend());
        boolean hasBlendDirectives = program.blend() != null || hasAttachmentBlends;
        ChaosGpuRenderState state = hasBlendDirectives ? directives : this.sharedDrawState;
        variant.cacheRenderState(state, hasAttachmentBlends);
        return state;
    }

    private ChaosGpuRenderState createFullscreenState(AvelProgram program, AvelProgram.Variant variant) {
        ChaosGpuBlend programBlend = program.blend() != null ? program.blend() : ChaosGpuBlend.OFF;
        ChaosGpuRenderState directives = overlayState(programBlend);
        boolean hasAttachmentBlends = applyAttachmentBlends(directives, program, variant);
        boolean hasBlendDirectives = program.blend() != null || hasAttachmentBlends;
        ChaosGpuRenderState state = hasBlendDirectives ? directives : this.sharedFullscreenState;
        variant.cacheRenderState(state, hasAttachmentBlends);
        return state;
    }

    private boolean applyAttachmentBlends(ChaosGpuRenderState state, AvelProgram program, AvelProgram.Variant variant) {
        if (!this.supportsAttachmentBlends) return false;
        AvelPassDirectives.Blend[] blends = this.passDirectives.attachmentBlends(program.stem(), variant.drawBuffers());
        if (blends == null) return false;
        for (int attachment = 0; attachment < blends.length; attachment++) {
            if (blends[attachment] != null) state.blend(attachment, toGpuBlend(blends[attachment]));
        }
        return true;
    }

    private static int scaledExtent(int extent, float fraction) {
        return (int) (extent * fraction);
    }

    private static ChaosGpuBlend.Factor toGpuFactor(AvelPassDirectives.Factor factor) {
        return ChaosGpuBlend.Factor.valueOf(factor.name());
    }

    //#if MC >= 26.3
    //$$ private ChaosGpuBlend hostBlend = ChaosGpuBlend.OFF;
//$$
    //$$ public void hostBlend(ChaosGpuBlend hostBlend) {
        //$$ this.hostBlend = hostBlend;
    //$$ }
//$$
    //$$ private void applyHostBlend(ChaosGpuRenderState state, AvelProgram program, AvelProgram.Variant variant) {
        //$$ if (program.blend() == null) state.blend(this.hostBlend);
    //$$ }
    //#else
    private final AvelBlendTracker.SavedBlend blendBeforeDraw = new AvelBlendTracker.SavedBlend();
    private boolean isBlendBeforeDrawSaved;
    private boolean hasDrawChangedAttachmentBlends;

    public void restoreBlendBeforeDraw() {
        if (!this.isBlendBeforeDrawSaved) return;
        this.isBlendBeforeDrawSaved = false;
        AvelBlendTracker.restore(this.blendBeforeDraw, this.hasDrawChangedAttachmentBlends);
        this.hasDrawChangedAttachmentBlends = false;
    }

    private void applyHostBlend(ChaosGpuRenderState state, AvelProgram program, AvelProgram.Variant variant) {
        if (state == this.sharedDrawState) return;
        saveBlendBeforeDraw(variant);
        boolean keepsDrawBlendOnUnsetAttachments = program.blend() == null;
        if (keepsDrawBlendOnUnsetAttachments) state.blend(AvelBlendTracker.current());
    }
    //#endif

    //#if MC < 26.3
    private void saveBlendBeforeDraw(AvelProgram.Variant variant) {
        if (!this.isBlendBeforeDrawSaved) {
            AvelBlendTracker.save(this.blendBeforeDraw);
            this.isBlendBeforeDrawSaved = true;
        }
        this.hasDrawChangedAttachmentBlends |= variant.hasAttachmentBlends();
    }
    //#endif
}
