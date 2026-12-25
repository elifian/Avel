package dev.elifian.avel.common.runtime.host;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class AvelFrameInput {
    public final Matrix4f modelView = new Matrix4f();
    public final Matrix4f projection = new Matrix4f();
    public Camera camera;
    public ClientLevel level;
    public LevelRenderer levelRenderer;
    public float partialTick;
    public long frameNanos;
    public int width;
    public int height;

    public AvelFrameInput set(Matrix4fc modelView, Matrix4fc projection, Camera camera, ClientLevel level, LevelRenderer levelRenderer, float partialTick, long frameNanos, int width, int height) {
        this.modelView.set(modelView);
        this.projection.set(projection);
        this.camera = camera;
        this.level = level;
        this.levelRenderer = levelRenderer;
        this.partialTick = partialTick;
        this.frameNanos = frameNanos;
        this.width = width;
        this.height = height;
        return this;
    }
}
