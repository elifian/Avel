package dev.elifian.avel.common.runtime.graph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The draw keys the scene drew in its last frames, by view. A plan about to swap in finishes the variants of these keys
 * first, so its first frame does not wait for the driver; keys live for the session, so this holds across packs and
 * runtimes. Render thread only.
 */
public final class AvelRecentDraws {
    /** Shadow maps render every few frames at their cadence, so the last frame of the shadow view spans this many. */
    private static final int RECENT_FRAMES = 8;

    private static int frame = RECENT_FRAMES;
    private static int[] mainFrames = new int[0];
    private static int[] shadowFrames = new int[0];
    private static AvelDrawKey[] keys = new AvelDrawKey[0];

    private AvelRecentDraws() {
    }

    public static void beginFrame() {
        frame++;
    }

    public static void drawn(AvelDrawKey key, boolean isShadow) {
        int slot = key.slot();
        if (keys.length <= slot) {
            int count = AvelDrawKey.count();
            keys = Arrays.copyOf(keys, count);
            mainFrames = Arrays.copyOf(mainFrames, count);
            shadowFrames = Arrays.copyOf(shadowFrames, count);
        }
        keys[slot] = key;
        if (isShadow) shadowFrames[slot] = frame;
        else mainFrames[slot] = frame;
    }

    /** The keys the view drew in its last frames. */
    public static List<AvelDrawKey> keys(boolean isShadow) {
        int[] frames = isShadow ? shadowFrames : mainFrames;
        List<AvelDrawKey> recent = new ArrayList<>();
        for (int slot = 0; slot < frames.length; slot++) {
            if (frames[slot] > frame - RECENT_FRAMES) recent.add(keys[slot]);
        }
        return recent;
    }
}
