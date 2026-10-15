package dev.elifian.chaoslumen.common.runtime.texture.target;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;

public final class LumenTextureSizes {
    private static final int GL_TEXTURE0 = 0x84C0;
    private static final int GL_TEXTURE_2D = 0x0DE1;
    private static final int TRACKED_TEXTURE_UNITS = 32;
    private static final int NO_TEXTURE = 0;
    private static final long UNSIGNED_INT_MASK = 0xFFFFFFFFL;

    private static final int[] BOUND_TEXTURE_BY_UNIT = new int[TRACKED_TEXTURE_UNITS];
    private static final Int2LongOpenHashMap PACKED_SIZE_BY_TEXTURE = new Int2LongOpenHashMap();

    private LumenTextureSizes() {
    }

    public static void bound(int activeTexture, int id) {
        int unit = textureUnitOf(activeTexture);
        if (isTrackedUnit(unit)) {
            BOUND_TEXTURE_BY_UNIT[unit] = id;
        }
    }

    public static void allocated(int target, int activeTexture, int width, int height) {
        int unit = textureUnitOf(activeTexture);
        if (target != GL_TEXTURE_2D || !isTrackedUnit(unit)) {
            return;
        }
        int boundTexture = BOUND_TEXTURE_BY_UNIT[unit];
        if (boundTexture > NO_TEXTURE) {
            PACKED_SIZE_BY_TEXTURE.put(boundTexture, packSize(width, height));
        }
    }

    public static void deleted(int id) {
        PACKED_SIZE_BY_TEXTURE.remove(id);
    }

    public static long size(int id) {
        return PACKED_SIZE_BY_TEXTURE.get(id);
    }

    private static int textureUnitOf(int activeTexture) {
        return activeTexture - GL_TEXTURE0;
    }

    private static boolean isTrackedUnit(int unit) {
        return unit >= 0 && unit < TRACKED_TEXTURE_UNITS;
    }

    private static long packSize(int width, int height) {
        return (long) width << Integer.SIZE | (height & UNSIGNED_INT_MASK);
    }
}
