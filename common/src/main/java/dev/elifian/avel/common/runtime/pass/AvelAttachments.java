package dev.elifian.avel.common.runtime.pass;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;

public final class AvelAttachments {
    private static final int[][] SEQUENTIAL_BY_COUNT = new int[AvelTargets.MAX_COLOR_BUFFERS + 1][];

    private AvelAttachments() {
    }

    public static int[] sequential(int count) {
        int[] attachments = SEQUENTIAL_BY_COUNT[count];
        if (attachments == null) {
            attachments = new int[count];
            for (int i = 0; i < count; i++) {
                attachments[i] = i;
            }
            SEQUENTIAL_BY_COUNT[count] = attachments;
        }
        return attachments;
    }

    public static ChaosGpuTexture[][] reusableTextureArrays() {
        return new ChaosGpuTexture[AvelTargets.MAX_COLOR_BUFFERS + 1][];
    }

    public static ChaosGpuTexture[] reusableTextures(ChaosGpuTexture[][] texturesByCount, int count) {
        ChaosGpuTexture[] textures = texturesByCount[count];
        if (textures == null) {
            textures = new ChaosGpuTexture[count];
            texturesByCount[count] = textures;
        }
        return textures;
    }
}
