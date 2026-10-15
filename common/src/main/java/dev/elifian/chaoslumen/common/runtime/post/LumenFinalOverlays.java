package dev.elifian.chaoslumen.common.runtime.post;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.runtime.effect.LumenSkyOverride;
import dev.elifian.chaoslumen.common.runtime.pass.LumenFullscreenPass;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassStates;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenStandardUniforms;
import java.util.EnumMap;
import java.util.Map;

public final class LumenFinalOverlays {
    private static final String SKY_COMPOSITE_SHADER = "runtime/sky_override_composite.fsh";
    private static final String SKY_TINT_SHADER = "runtime/sky_tint.fsh";
    private static final String EXPOSURE_SHADER = "runtime/exposure.fsh";
    private static final String SKY_COMPOSITE_LABEL = "lumen sky override";
    private static final String SKY_TINT_LABEL = "lumen sky tint";
    private static final String EXPOSURE_LABEL = "lumen exposure";
    private static final float NEUTRAL_EXPOSURE = 1.0f;

    private final ChaosGpuRenderState skyOverPackState = LumenPassStates.overlayState(new ChaosGpuBlend(
            ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ONE_MINUS_SRC_ALPHA, ChaosGpuBlend.Factor.ONE,
            ChaosGpuBlend.Factor.ONE_MINUS_SRC_ALPHA));
    private final ChaosGpuRenderState darkenState = LumenPassStates.overlayState(new ChaosGpuBlend(
            ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.SRC_COLOR, ChaosGpuBlend.Factor.ZERO,
            ChaosGpuBlend.Factor.ONE));
    private final ChaosGpuRenderState brightenState = LumenPassStates.overlayState(new ChaosGpuBlend(
            ChaosGpuBlend.Factor.DST_COLOR, ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ZERO,
            ChaosGpuBlend.Factor.ONE));
    private final LumenProgramLibrary library;
    private final LumenFullscreenPass fullscreenPass;
    private final LumenSkyOverride skyOverride;
    private final LumenStandardUniforms standardUniforms;
    private final boolean appliesSkyColor;
    private LumenProgram skyCompositeProgram;
    private LumenProgram skyTintProgram;
    private LumenProgram exposureProgram;

    public LumenFinalOverlays(LumenProgramLibrary library, LumenFullscreenPass fullscreenPass,
            LumenSkyOverride skyOverride, LumenStandardUniforms standardUniforms, boolean appliesSkyColor) {
        this.library = library;
        this.fullscreenPass = fullscreenPass;
        this.skyOverride = skyOverride;
        this.standardUniforms = standardUniforms;
        this.appliesSkyColor = appliesSkyColor;
    }

    public void drawOverMainTarget() {
        if (!this.appliesSkyColor && this.standardUniforms.skyTintCoverage() > 0.0f) {
            drawOverlay(skyTintProgram(), this.darkenState, SKY_TINT_LABEL);
        }
        if (this.skyOverride.isUsedThisFrame()) {
            drawOverlay(skyCompositeProgram(), this.skyOverPackState, SKY_COMPOSITE_LABEL);
        }
        float exposure = this.standardUniforms.exposure();
        if (exposure != NEUTRAL_EXPOSURE) {
            ChaosGpuRenderState state = exposure < NEUTRAL_EXPOSURE ? this.darkenState : this.brightenState;
            drawOverlay(exposureProgram(), state, EXPOSURE_LABEL);
        }
    }

    private LumenProgram skyCompositeProgram() {
        if (this.skyCompositeProgram == null) {
            this.skyCompositeProgram = overlayProgram(SKY_COMPOSITE_SHADER);
        }
        return this.skyCompositeProgram;
    }

    private LumenProgram skyTintProgram() {
        if (this.skyTintProgram == null) {
            this.skyTintProgram = overlayProgram(SKY_TINT_SHADER);
        }
        return this.skyTintProgram;
    }

    private LumenProgram exposureProgram() {
        if (this.exposureProgram == null) {
            this.exposureProgram = overlayProgram(EXPOSURE_SHADER);
        }
        return this.exposureProgram;
    }

    private LumenProgram overlayProgram(String fragmentShader) {
        if (!this.library.hasDimension()) {
            return null;
        }
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        stages.put(LumenShaderStage.VERTEX, LumenModPass.DEFAULT_VERTEX);
        stages.put(LumenShaderStage.FRAGMENT, LumenShaderResources.load(fragmentShader));
        return this.library.syntheticProgram(LumenProgramKind.FINAL, stages);
    }

    private void drawOverlay(LumenProgram program, ChaosGpuRenderState state, String label) {
        if (program == null) {
            return;
        }
        LumenProgram.Variant variant = program.drawVariant(LumenVertexLayouts.fullscreen());
        if (variant.isFailed()) {
            return;
        }
        this.fullscreenPass.renderToMainTarget(program, variant, state, label);
    }
}
