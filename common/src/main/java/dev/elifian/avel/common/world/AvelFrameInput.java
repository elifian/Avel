package dev.elifian.avel.common.world;

import net.minecraft.client.Camera;
import org.joml.Matrix4f;

public final class AvelFrameInput {
    public final Matrix4f modelView = new Matrix4f();
    public final Matrix4f projection = new Matrix4f();
    public Camera camera;
    public float partialTick;
    public long frameNanos;
    public int width;
    public int height;

    public AvelFrameInput set(Matrix4f modelView, Matrix4f projection, Camera camera, float partialTick,
            long frameNanos,
            int width, int height) {
        this.modelView.set(modelView);
        this.projection.set(projection);
        this.camera = camera;
        this.partialTick = partialTick;
        this.frameNanos = frameNanos;
        this.width = width;
        this.height = height;
        return this;
    }
}
