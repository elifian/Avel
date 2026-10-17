package dev.elifian.avel.common.runtime.post;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.runtime.effect.AvelSkyOverride;
import dev.elifian.avel.common.runtime.pass.AvelFullscreenPass;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import java.util.EnumMap;
import java.util.Map;

public final class AvelFinalOverlays {
    private static final String SKY_COMPOSITE_SHADER = "runtime/sky_override_composite.fsh";
    private static final String SKY_TINT_SHADER = "runtime/sky_tint.fsh";
    private static final String EXPOSURE_SHADER = "runtime/exposure.fsh";
    private static final String SKY_COMPOSITE_LABEL = "avel sky override";
    private static final String SKY_TINT_LABEL = "avel sky tint";
    private static final String EXPOSURE_LABEL = "avel exposure";
    private static final float NEUTRAL_EXPOSURE = 1.0f;

    private final ChaosGpuRenderState skyOverPackState = AvelPassStates.overlayState(new ChaosGpuBlend(
            ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ONE_MINUS_SRC_ALPHA, ChaosGpuBlend.Factor.ONE,
            ChaosGpuBlend.Factor.ONE_MINUS_SRC_ALPHA));
    private final ChaosGpuRenderState darkenState = AvelPassStates.overlayState(new ChaosGpuBlend(
            ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.SRC_COLOR, ChaosGpuBlend.Factor.ZERO,
            ChaosGpuBlend.Factor.ONE));
    private final ChaosGpuRenderState brightenState = AvelPassStates.overlayState(new ChaosGpuBlend(
            ChaosGpuBlend.Factor.DST_COLOR, ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ZERO,
            ChaosGpuBlend.Factor.ONE));
    private final AvelProgramLibrary library;
    private final AvelFullscreenPass fullscreenPass;
    private final AvelSkyOverride skyOverride;
    private final AvelStandardUniforms standardUniforms;
    private final boolean appliesSkyColor;
    private AvelProgram skyCompositeProgram;
    private AvelProgram skyTintProgram;
    private AvelProgram exposureProgram;

    public AvelFinalOverlays(AvelProgramLibrary library, AvelFullscreenPass fullscreenPass,
            AvelSkyOverride skyOverride, AvelStandardUniforms standardUniforms, boolean appliesSkyColor) {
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

    private AvelProgram skyCompositeProgram() {
        if (this.skyCompositeProgram == null) {
            this.skyCompositeProgram = overlayProgram(SKY_COMPOSITE_SHADER);
        }
        return this.skyCompositeProgram;
    }

    private AvelProgram skyTintProgram() {
        if (this.skyTintProgram == null) {
            this.skyTintProgram = overlayProgram(SKY_TINT_SHADER);
        }
        return this.skyTintProgram;
    }

    private AvelProgram exposureProgram() {
        if (this.exposureProgram == null) {
            this.exposureProgram = overlayProgram(EXPOSURE_SHADER);
        }
        return this.exposureProgram;
    }

    private AvelProgram overlayProgram(String fragmentShader) {
        if (!this.library.hasDimension()) {
            return null;
        }
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, AvelModPass.DEFAULT_VERTEX);
        stages.put(AvelShaderStage.FRAGMENT, AvelShaderResources.load(fragmentShader));
        return this.library.syntheticProgram(AvelProgramKind.FINAL, stages);
    }

    private void drawOverlay(AvelProgram program, ChaosGpuRenderState state, String label) {
        if (program == null) {
            return;
        }
        AvelProgram.Variant variant = program.drawVariant(AvelVertexLayouts.fullscreen());
        if (variant.isFailed()) {
            return;
        }
        this.fullscreenPass.renderToMainTarget(program, variant, state, label);
    }
}
