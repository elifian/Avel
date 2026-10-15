package dev.elifian.chaoslumen.common.runtime.pass;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;

public final class LumenAttachments {
    private static final int[][] SEQUENTIAL_BY_COUNT = new int[LumenTargets.MAX_COLOR_BUFFERS + 1][];

    private LumenAttachments() {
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
        return new ChaosGpuTexture[LumenTargets.MAX_COLOR_BUFFERS + 1][];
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
