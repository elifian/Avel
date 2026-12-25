//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.region;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.api.region.AvelRegionShape;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.gl.AvelGlTestExecutors;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlExecutor;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import org.joml.Matrix3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.system.MemoryUtil;

/**
 * Cuts an oval window out of a full-screen rectangle on a hidden GL 4.6 core context: the region view's color and depth
 * stay inside the oval, the main view's come back in the corners around it.
 */
class AvelRegionMaskGlTest {
    private static final int SIZE = 8;
    private static final int CENTER = (SIZE / 2) * SIZE + SIZE / 2;
    private static final int CORNER = 0;
    private static final float TOLERANCE = 0.01f;
    private static final float MAIN_DEPTH = 0.5f;
    private static final float REGION_DEPTH = 0.1f;
    /** Mask depths of runtime/region/mask.fsh. */
    private static final float INSIDE = 0.75f;
    private static final float OUTSIDE = 0.25f;

    @TempDir
    Path programCache;

    @Test
    void ovalWindowKeepsTheRegionViewInsideAndRestoresTheMainViewAround() {
        AvelGlTestExecutors.run(this.programCache, AvelRegionMaskGlTest::cutOval);
    }

    private static void cutOval(ChaosGlExecutor executor) {
        ChaosGpuTexture color = executor.createTexture2D("color", ChaosGpuTextureFormat.RGBA16F, SIZE, SIZE, 1);
        ChaosGpuTexture depth = executor.createTexture2D("depth", ChaosGpuTextureFormat.DEPTH32F, SIZE, SIZE, 1);
        ChaosGpuRenderTarget target = executor.createRenderTarget("scene", new ChaosGpuTexture[] {color}, depth);
        AvelRegionMask mask = new AvelRegionMask(executor);
        AvelRegionMask.Targets targets = new AvelRegionMask.Targets() {
            @Override
            public void forEachRegionColor(BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> collector) {
                collector.accept(color, ChaosGpuTextureFormat.RGBA16F);
            }

            @Override
            public ChaosGpuTexture sceneDepth() {
                return depth;
            }
        };
        int[] rect = {0, 0, SIZE, SIZE};
        try {
            executor.clearColorAttachments(target, new float[] {1.0f, 0.0f, 0.0f, 1.0f});
            executor.clearDepth(target, MAIN_DEPTH);
            while (!mask.isReady()) Thread.onSpinWait();
            mask.capture(rect, new AvelRegionShape(ndcToUv(), true, null, false), targets);
            executor.clearColorAttachments(target, new float[] {0.0f, 1.0f, 0.0f, 1.0f});
            executor.clearDepth(target, REGION_DEPTH);
            mask.restoreOutside(rect);
            float[] colors = read(executor, color);
            assertTexel(1.0f, colors, CENTER, 1, "region color inside the oval");
            assertTexel(1.0f, colors, CORNER, 0, "main view color in the corner");
            assertTexel(0.0f, colors, CORNER, 1, "no region color in the corner");
            float[] depths = read(executor, depth);
            assertTexel(REGION_DEPTH, depths, CENTER, 0, "region depth inside the oval");
            assertTexel(MAIN_DEPTH, depths, CORNER, 0, "main view depth in the corner");
            float[] maskDepths = read(executor, mask.depth());
            assertTexel(INSIDE, maskDepths, CENTER, 0, "mask inside the oval");
            assertTexel(OUTSIDE, maskDepths, CORNER, 0, "mask in the corner");
        } finally {
            mask.close();
            target.close();
            color.close();
            depth.close();
        }
    }

    /** Maps the screen to the unit square: u = (x + 1) / 2, v = (y + 1) / 2, so the oval is inscribed in the screen. */
    private static Matrix3f ndcToUv() {
        return new Matrix3f().scaling(0.5f, 0.5f, 1.0f).setColumn(2, 0.5f, 0.5f, 1.0f);
    }

    private static float[] read(ChaosGpuExecutor executor, ChaosGpuTexture texture) {
        FloatBuffer texels = MemoryUtil.memAllocFloat(texture.width() * texture.height() * 4);
        try {
            executor.readTexture(texture, texels);
            float[] values = new float[texels.capacity()];
            texels.get(values);
            return values;
        } finally {
            MemoryUtil.memFree(texels);
        }
    }

    private static void assertTexel(float expected, float[] texels, int texel, int channel, String what) {
        assertEquals(expected, texels[texel * 4 + channel], TOLERANCE, what);
    }
}
