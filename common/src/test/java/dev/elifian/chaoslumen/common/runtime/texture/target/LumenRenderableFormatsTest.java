package dev.elifian.chaoslumen.common.runtime.texture.target;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LumenRenderableFormatsTest {
    private final List<String> problems = new ArrayList<>();

    @Test
    void floatStepsDown() {
        LumenRenderableFormats halfFloatGpu = formatsWithout(ChaosGpuTextureFormat.RGBA32F);
        assertEquals(ChaosGpuTextureFormat.RGBA16F, halfFloatGpu.resolve("colortex1Format", ChaosGpuTextureFormat.RGBA32F));

        LumenRenderableFormats noWideFloatGpu = formatsWithout(ChaosGpuTextureFormat.RGBA32F, ChaosGpuTextureFormat.RGBA16F);
        assertEquals(ChaosGpuTextureFormat.RGBA8, noWideFloatGpu.resolve("colortex2Format", ChaosGpuTextureFormat.RGBA32F));
    }

    @Test
    void packedFloatNoAlpha() {
        LumenRenderableFormats formats = formatsWithout(ChaosGpuTextureFormat.RGB16F, ChaosGpuTextureFormat.RGBA16F);
        assertEquals(ChaosGpuTextureFormat.R11F_G11F_B10F, formats.resolve("colortex3Format", ChaosGpuTextureFormat.RGB16F));
        assertEquals(ChaosGpuTextureFormat.RGBA8, formats.resolve("colortex4Format", ChaosGpuTextureFormat.RGBA16F));
    }

    @Test
    void rgbBecomesRgba() {
        LumenRenderableFormats formats = formatsWithout(ChaosGpuTextureFormat.RGB8, ChaosGpuTextureFormat.RGB32F);
        assertEquals(ChaosGpuTextureFormat.RGBA8, formats.resolve("colortex0Format", ChaosGpuTextureFormat.RGB8));
        assertEquals(ChaosGpuTextureFormat.RGBA32F, formats.resolve("colortex1Format", ChaosGpuTextureFormat.RGB32F));
    }

    @Test
    void noFloatTargets() {
        LumenRenderableFormats formats = new LumenRenderableFormats(format -> true, false, this.problems::add);
        assertEquals(ChaosGpuTextureFormat.RGBA8, formats.resolve("colortex5Format", ChaosGpuTextureFormat.RGB16F));
        assertEquals(List.of("colortex5Format RGB16F is not renderable on this GPU, using RGBA8"), this.problems);
    }

    @Test
    void integerFallback() {
        LumenRenderableFormats widerOnly = formatsWithout(ChaosGpuTextureFormat.R32UI);
        assertEquals(ChaosGpuTextureFormat.RGBA32UI, widerOnly.resolve("colortex6Format", ChaosGpuTextureFormat.R32UI));

        LumenRenderableFormats noUnsignedIntegers = formatsWithout(ChaosGpuTextureFormat.R32UI, ChaosGpuTextureFormat.RGBA32UI);
        assertThrows(IllegalStateException.class, () -> noUnsignedIntegers.resolve("colortex7Format", ChaosGpuTextureFormat.R32UI));
    }

    @Test
    void substitutionReportedOnce() {
        LumenRenderableFormats formats = formatsWithout(ChaosGpuTextureFormat.RGBA16F);
        formats.resolve("shadowcolor0Format", ChaosGpuTextureFormat.RGBA16F);
        formats.resolve("shadowcolor0Format", ChaosGpuTextureFormat.RGBA16F);
        formats.resolve("shadowcolor1Format", ChaosGpuTextureFormat.RGBA16F);
        assertEquals(List.of("shadowcolor0Format RGBA16F is not renderable on this GPU, using RGBA8", "shadowcolor1Format RGBA16F is not renderable on this GPU, using RGBA8"), this.problems);
    }

    private LumenRenderableFormats formatsWithout(ChaosGpuTextureFormat first, ChaosGpuTextureFormat... rest) {
        Set<ChaosGpuTextureFormat> unrenderable = EnumSet.of(first, rest);
        return new LumenRenderableFormats(format -> !unrenderable.contains(format), true, this.problems::add);
    }
}
