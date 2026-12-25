package dev.elifian.avel.common.baseline;

import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A fixed GL context the baseline pretends to run on; every value the pack loader reads from the GPU is set here. */
record AvelBaselineDriver(String name, String vendor, String renderer, int glVersion, Set<AvelPackFeature> features) {
    static final AvelBaselineDriver GL46 = new AvelBaselineDriver("gl46", "NVIDIA Corporation", "NVIDIA GeForce RTX 4070/PCIe/SSE2", 460, AvelPackFeature.all());
    static final AvelBaselineDriver GL41 = new AvelBaselineDriver("gl41", "Apple", "Apple M2", 410, gl41Features());
    static final List<AvelBaselineDriver> ALL = List.of(GL46, GL41);

    private static final int COMPUTE_GL_VERSION = 430;
    private static final int CORE_GLSL_VERSION = 330;

    Map<String, String> macros() {
        return AvelPackLoader.glMacros(this.vendor, this.renderer, this.glVersion, this.glVersion);
    }

    int maxGlslVersion() {
        return Math.max(CORE_GLSL_VERSION, this.glVersion);
    }

    boolean hasComputeShaders() {
        return this.glVersion >= COMPUTE_GL_VERSION;
    }

    private static Set<AvelPackFeature> gl41Features() {
        Set<AvelPackFeature> features = EnumSet.copyOf(AvelPackFeature.independentOfGpu());
        features.add(AvelPackFeature.TESSELLATION_SHADERS);
        features.add(AvelPackFeature.PER_BUFFER_BLENDING);
        return features;
    }
}
