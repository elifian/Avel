package dev.elifian.chaoslumen.common.runtime.texture.target;

import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R11F_G11F_B10F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R16;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R16F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R16UI;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R32F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R32I;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R32UI;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R8;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R8I;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.R8UI;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RG16;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RG16F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RG32F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RG8;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGB10_A2;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGB16;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGB16F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGB32F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGB8;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA16;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA16F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA16UI;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA32F;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA32I;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA32UI;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA8;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA8UI;
import static dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat.RGBA8_SNORM;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class LumenRenderableFormats {
    private static final Set<ChaosGpuTextureFormat> FLOAT_FORMATS = EnumSet.of(R16F, R32F, RG16F, RG32F, RGB16F,
            RGB32F, R11F_G11F_B10F, RGBA16F, RGBA32F);
    private static final Map<ChaosGpuTextureFormat, List<ChaosGpuTextureFormat>> FALLBACKS = fallbackChains();

    private final Predicate<ChaosGpuTextureFormat> isColorRenderable;
    private final boolean hasFloatTargets;
    private final Consumer<String> problemReporter;
    private final Set<String> reportedSubstitutions = new HashSet<>();

    LumenRenderableFormats(Predicate<ChaosGpuTextureFormat> isColorRenderable, boolean hasFloatTargets,
            Consumer<String> problemReporter) {
        this.isColorRenderable = isColorRenderable;
        this.hasFloatTargets = hasFloatTargets;
        this.problemReporter = problemReporter;
    }

    static LumenRenderableFormats of(ChaosGpuExecutor executor, Consumer<String> problemReporter) {
        return new LumenRenderableFormats(executor::isColorRenderable,
                executor.supports(ChaosGpuFeature.FLOAT_RENDER_TARGET), problemReporter);
    }

    ChaosGpuTextureFormat resolve(String settingName, ChaosGpuTextureFormat requested) {
        if (isUsable(requested)) {
            return requested;
        }
        for (ChaosGpuTextureFormat candidate : FALLBACKS.getOrDefault(requested, List.of())) {
            if (isUsable(candidate)) {
                reportSubstitution(settingName, requested, candidate);
                return candidate;
            }
        }
        throw new IllegalStateException(settingName + " " + requested + " is not renderable on this GPU"
                + " and has no renderable fallback");
    }

    private boolean isUsable(ChaosGpuTextureFormat format) {
        boolean isFloatAllowed = this.hasFloatTargets || !FLOAT_FORMATS.contains(format);
        return isFloatAllowed && this.isColorRenderable.test(format);
    }

    private void reportSubstitution(String settingName, ChaosGpuTextureFormat requested,
            ChaosGpuTextureFormat substitute) {
        String message = settingName + " " + requested + " is not renderable on this GPU, using " + substitute;
        if (this.reportedSubstitutions.add(message)) {
            this.problemReporter.accept(message);
        }
    }

    private static Map<ChaosGpuTextureFormat, List<ChaosGpuTextureFormat>> fallbackChains() {
        Map<ChaosGpuTextureFormat, List<ChaosGpuTextureFormat>> chains = new EnumMap<>(ChaosGpuTextureFormat.class);
        chains.put(R8, List.of(RGBA8));
        chains.put(RG8, List.of(RGBA8));
        chains.put(RGB8, List.of(RGBA8));
        chains.put(R16, List.of(RGBA16, RGBA8));
        chains.put(RG16, List.of(RGBA16, RGBA8));
        chains.put(RGB16, List.of(RGBA16, RGBA8));
        chains.put(RGBA16, List.of(RGBA8));
        chains.put(RGB10_A2, List.of(RGBA16, RGBA8));
        chains.put(RGBA8_SNORM, List.of(RGBA16, RGBA8));
        chains.put(R16F, List.of(RG16F, RGBA16F, R11F_G11F_B10F, RGBA8));
        chains.put(RG16F, List.of(RGBA16F, R11F_G11F_B10F, RGBA8));
        chains.put(RGB16F, List.of(RGBA16F, R11F_G11F_B10F, RGBA8));
        chains.put(R32F, List.of(RG32F, RGBA32F, RGBA16F, R11F_G11F_B10F, RGBA8));
        chains.put(RG32F, List.of(RGBA32F, RGBA16F, R11F_G11F_B10F, RGBA8));
        chains.put(RGB32F, List.of(RGBA32F, RGBA16F, R11F_G11F_B10F, RGBA8));
        chains.put(R11F_G11F_B10F, List.of(RGBA16F, RGBA8));
        chains.put(RGBA16F, List.of(RGBA8));
        chains.put(RGBA32F, List.of(RGBA16F, RGBA8));
        chains.put(R8UI, List.of(RGBA8UI, RGBA16UI, RGBA32UI));
        chains.put(R16UI, List.of(RGBA16UI, RGBA32UI));
        chains.put(R32UI, List.of(RGBA32UI));
        chains.put(RGBA8UI, List.of(RGBA16UI, RGBA32UI));
        chains.put(RGBA16UI, List.of(RGBA32UI));
        chains.put(R8I, List.of(R32I, RGBA32I));
        chains.put(R32I, List.of(RGBA32I));
        return chains;
    }
}
