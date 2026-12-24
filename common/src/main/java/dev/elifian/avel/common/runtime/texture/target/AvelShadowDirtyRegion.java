package dev.elifian.avel.common.runtime.texture.target;

import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

public final class AvelShadowDirtyRegion implements AvelPhaseRenderer.ShadowBoxes {
    private static final int TEXEL_MARGIN = 4;
    private static final int CORNERS = 8;

    private final int resolution;
    private final boolean isDistortionKnown;
    private final float distortion;
    private final Matrix4f viewProjection = new Matrix4f();
    private final Vector4f corner = new Vector4f();
    private double cameraX;
    private double cameraY;
    private double cameraZ;
    private boolean isUnbounded = true;
    private int left;
    private int bottom;
    private int right;
    private int top;
    private boolean wasUnbounded = true;
    private int previousLeft;
    private int previousBottom;
    private int previousRight;
    private int previousTop;
    private boolean isHeldUnbounded = true;
    private int heldLeft;
    private int heldBottom;
    private int heldRight;
    private int heldTop;

    public AvelShadowDirtyRegion(int resolution, float distortion) {
        this.resolution = resolution;
        this.isDistortionKnown = distortion >= 0.0f && distortion < 1.0f;
        this.distortion = distortion;
        clearRegion();
    }

    public void begin(Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ) {
        this.viewProjection.set(projection).mul(modelView);
        this.cameraX = cameraX;
        this.cameraY = cameraY;
        this.cameraZ = cameraZ;
        this.isUnbounded = !this.isDistortionKnown || !this.viewProjection.isAffine();
        clearRegion();
    }

    @Override
    public void markUnbounded() {
        this.isUnbounded = true;
    }

    public void invalidate() {
        this.wasUnbounded = true;
    }

    public void end() {
        this.wasUnbounded = this.isUnbounded;
        this.previousLeft = this.left;
        this.previousBottom = this.bottom;
        this.previousRight = this.right;
        this.previousTop = this.top;
    }

    void hold() {
        this.isHeldUnbounded = this.isUnbounded;
        this.heldLeft = this.left;
        this.heldBottom = this.bottom;
        this.heldRight = this.right;
        this.heldTop = this.top;
    }

    void addHeld() {
        if (this.isHeldUnbounded) {
            this.isUnbounded = true;
            return;
        }
        if (this.heldRight <= this.heldLeft) return;
        this.left = Math.min(this.left, this.heldLeft);
        this.bottom = Math.min(this.bottom, this.heldBottom);
        this.right = Math.max(this.right, this.heldRight);
        this.top = Math.max(this.top, this.heldTop);
    }

    @Override
    public void addBox(AABB box, double margin) {
        addBox(box.minX - margin, box.minY - margin, box.minZ - margin, box.maxX + margin, box.maxY + margin, box.maxZ + margin);
    }

    @Override
    public void addBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (this.isUnbounded) return;
        float minNdcX = Float.POSITIVE_INFINITY;
        float minNdcY = Float.POSITIVE_INFINITY;
        float maxNdcX = Float.NEGATIVE_INFINITY;
        float maxNdcY = Float.NEGATIVE_INFINITY;
        for (int index = 0; index < CORNERS; index++) {
            double x = (index & 1) == 0 ? minX : maxX;
            double y = (index & 2) == 0 ? minY : maxY;
            double z = (index & 4) == 0 ? minZ : maxZ;
            this.corner.set((float) (x - this.cameraX), (float) (y - this.cameraY), (float) (z - this.cameraZ), 1.0f);
            this.viewProjection.transform(this.corner);
            minNdcX = Math.min(minNdcX, this.corner.x);
            minNdcY = Math.min(minNdcY, this.corner.y);
            maxNdcX = Math.max(maxNdcX, this.corner.x);
            maxNdcY = Math.max(maxNdcY, this.corner.y);
        }
        addDistortedRegion(minNdcX, minNdcY, maxNdcX, maxNdcY);
    }

    void restore(ChaosGpuExecutor executor, ChaosGpuTexture source, ChaosGpuTexture target, boolean mayRestoreRegion) {
        if (!mayRestoreRegion || this.wasUnbounded) {
            executor.copyTexture(source, target);
        } else if (this.previousRight > this.previousLeft) {
            executor.copyTexture(source, target, this.previousLeft, this.previousBottom, this.previousRight - this.previousLeft, this.previousTop - this.previousBottom);
        }
        this.wasUnbounded = true;
    }

    private void addDistortedRegion(float minX, float minY, float maxX, float maxY) {
        float nearX = minX <= 0.0f && maxX >= 0.0f ? 0.0f : Math.min(Math.abs(minX), Math.abs(maxX));
        float farX = Math.max(Math.abs(minX), Math.abs(maxX));
        float nearY = minY <= 0.0f && maxY >= 0.0f ? 0.0f : Math.min(Math.abs(minY), Math.abs(maxY));
        float farY = Math.max(Math.abs(minY), Math.abs(maxY));
        float minU = Math.min(distort(minX, nearY), distort(minX, farY));
        float maxU = Math.max(distort(maxX, nearY), distort(maxX, farY));
        float minV = Math.min(distort(minY, nearX), distort(minY, farX));
        float maxV = Math.max(distort(maxY, nearX), distort(maxY, farX));
        if (!(maxU >= minU) || !(maxV >= minV)) {
            this.isUnbounded = true;
            return;
        }
        int texelLeft = floorTexel(minU);
        int texelBottom = floorTexel(minV);
        int texelRight = ceilTexel(maxU);
        int texelTop = ceilTexel(maxV);
        if (texelRight <= texelLeft || texelTop <= texelBottom) return;
        this.left = Math.min(this.left, texelLeft);
        this.bottom = Math.min(this.bottom, texelBottom);
        this.right = Math.max(this.right, texelRight);
        this.top = Math.max(this.top, texelTop);
    }

    private int floorTexel(float ndc) {
        return Mth.clamp(Mth.floor((ndc * 0.5f + 0.5f) * this.resolution) - TEXEL_MARGIN, 0, this.resolution);
    }

    private int ceilTexel(float ndc) {
        return Mth.clamp(Mth.ceil((ndc * 0.5f + 0.5f) * this.resolution) + TEXEL_MARGIN, 0, this.resolution);
    }

    private float distort(float value, float other) {
        return value / ((float) Math.sqrt(value * value + other * other) * this.distortion + 1.0f - this.distortion);
    }

    private void clearRegion() {
        this.left = this.resolution;
        this.bottom = this.resolution;
        this.right = 0;
        this.top = 0;
    }
}
