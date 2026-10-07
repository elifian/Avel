package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.runtime.texture.LumenTargets;

final class LumenAttachments {
    private static final int[][] SEQUENTIAL_BY_COUNT = new int[LumenTargets.MAX_COLOR_BUFFERS + 1][];

    private LumenAttachments() {
    }

    static int[] sequential(int count) {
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

    static ChaosGpuTexture[][] reusableTextureArrays() {
        return new ChaosGpuTexture[LumenTargets.MAX_COLOR_BUFFERS + 1][];
    }

    static ChaosGpuTexture[] reusableTextures(ChaosGpuTexture[][] texturesByCount, int count) {
        ChaosGpuTexture[] textures = texturesByCount[count];
        if (textures == null) {
            textures = new ChaosGpuTexture[count];
            texturesByCount[count] = textures;
        }
        return textures;
    }
}
