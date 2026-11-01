package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.api.temporal.AvelTemporal;
import java.nio.FloatBuffer;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

public final class AvelTemporalImpl implements AvelTemporal {
    public static final int MAX_ZONES = 16;
    private static final int RECT_VALUES = 4;
    private static final int BOX_VALUES = 6;
    private static final int FRAMES = 2;
    private static final int BOX_CORNERS = 8;
    private static final float PADDING_PIXELS = 4.0F;
    private static final float MIN_CLIP_W = 1.0E-4F;

    private final double[][] rects = new double[FRAMES][MAX_ZONES * RECT_VALUES];
    private final double[][] boxes = new double[FRAMES][MAX_ZONES * BOX_VALUES];
    private final int[] rectCounts = new int[FRAMES];
    private final int[] boxCounts = new int[FRAMES];
    private final Vector4f corner = new Vector4f();
    private int frame;
    private boolean isResetRequested;

    @Override
    public void resetHistory() {
        this.isResetRequested = true;
    }

    @Override
    public void rejectHistory(int x, int y, int width, int height) {
        int index = slot(this.rectCounts, MAX_ZONES);
        double[] store = this.rects[this.frame];
        int offset = index * RECT_VALUES;
        boolean isNew = index == this.rectCounts[this.frame];
        double maxX = x + width;
        double maxY = y + height;
        if (isNew) {
            store[offset] = x;
            store[offset + 1] = y;
            store[offset + 2] = maxX;
            store[offset + 3] = maxY;
            this.rectCounts[this.frame]++;
            return;
        }
        store[offset] = Math.min(store[offset], x);
        store[offset + 1] = Math.min(store[offset + 1], y);
        store[offset + 2] = Math.max(store[offset + 2], maxX);
        store[offset + 3] = Math.max(store[offset + 3], maxY);
    }

    @Override
    public void rejectHistory(AABB box) {
        int index = slot(this.boxCounts, MAX_ZONES);
        double[] store = this.boxes[this.frame];
        int offset = index * BOX_VALUES;
        boolean isNew = index == this.boxCounts[this.frame];
        if (isNew) {
            store[offset] = box.minX;
            store[offset + 1] = box.minY;
            store[offset + 2] = box.minZ;
            store[offset + 3] = box.maxX;
            store[offset + 4] = box.maxY;
            store[offset + 5] = box.maxZ;
            this.boxCounts[this.frame]++;
            return;
        }
        store[offset] = Math.min(store[offset], box.minX);
        store[offset + 1] = Math.min(store[offset + 1], box.minY);
        store[offset + 2] = Math.min(store[offset + 2], box.minZ);
        store[offset + 3] = Math.max(store[offset + 3], box.maxX);
        store[offset + 4] = Math.max(store[offset + 4], box.maxY);
        store[offset + 5] = Math.max(store[offset + 5], box.maxZ);
    }

    public boolean takeResetRequest() {
        boolean wasRequested = this.isResetRequested;
        this.isResetRequested = false;
        return wasRequested;
    }

    public int writeZones(FloatBuffer out, Matrix4fc viewProjection, double cameraX, double cameraY, double cameraZ, int width, int height) {
        int count = 0;
        for (int age = 0; age < FRAMES; age++) {
            double[] rectStore = this.rects[age];
            for (int index = 0; index < this.rectCounts[age]; index++) {
                int offset = index * RECT_VALUES;
                count = putZone(out, count, (float) rectStore[offset], (float) rectStore[offset + 1], (float) rectStore[offset + 2], (float) rectStore[offset + 3]);
            }
            double[] boxStore = this.boxes[age];
            for (int index = 0; index < this.boxCounts[age]; index++) {
                count = putBox(out, count, boxStore, index * BOX_VALUES, viewProjection, cameraX, cameraY, cameraZ, width, height);
            }
        }
        this.frame = 1 - this.frame;
        this.rectCounts[this.frame] = 0;
        this.boxCounts[this.frame] = 0;
        out.position(0).limit(count * RECT_VALUES);
        return count;
    }

    private int slot(int[] counts, int capacity) {
        return Math.min(counts[this.frame], capacity - 1);
    }

    private int putBox(FloatBuffer out, int count, double[] store, int offset, Matrix4fc viewProjection, double cameraX, double cameraY, double cameraZ, int width, int height) {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int index = 0; index < BOX_CORNERS; index++) {
            float x = (float) (store[offset + ((index & 1) == 0 ? 0 : 3)] - cameraX);
            float y = (float) (store[offset + ((index & 2) == 0 ? 1 : 4)] - cameraY);
            float z = (float) (store[offset + ((index & 4) == 0 ? 2 : 5)] - cameraZ);
            this.corner.set(x, y, z, 1.0F).mul(viewProjection);
            if (this.corner.w <= MIN_CLIP_W) return putZone(out, count, 0.0F, 0.0F, width, height);
            float pixelX = (this.corner.x / this.corner.w * 0.5F + 0.5F) * width;
            float pixelY = (this.corner.y / this.corner.w * 0.5F + 0.5F) * height;
            minX = Math.min(minX, pixelX);
            minY = Math.min(minY, pixelY);
            maxX = Math.max(maxX, pixelX);
            maxY = Math.max(maxY, pixelY);
        }
        return putZone(out, count, minX - PADDING_PIXELS, minY - PADDING_PIXELS, maxX + PADDING_PIXELS, maxY + PADDING_PIXELS);
    }

    private static int putZone(FloatBuffer out, int count, float minX, float minY, float maxX, float maxY) {
        if (count == MAX_ZONES) {
            int offset = (MAX_ZONES - 1) * RECT_VALUES;
            out.put(offset, Math.min(out.get(offset), minX));
            out.put(offset + 1, Math.min(out.get(offset + 1), minY));
            out.put(offset + 2, Math.max(out.get(offset + 2), maxX));
            out.put(offset + 3, Math.max(out.get(offset + 3), maxY));
            return count;
        }
        int offset = count * RECT_VALUES;
        out.put(offset, minX);
        out.put(offset + 1, minY);
        out.put(offset + 2, maxX);
        out.put(offset + 3, maxY);
        return count + 1;
    }
}
