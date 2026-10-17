package dev.elifian.avel.common.runtime.uniform.view;

import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.world.AvelFrameInput;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

public final class AvelViewMatrices {
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f modelViewInverse = new Matrix4f();
    private final Matrix4f previousModelView = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f projectionInverse = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();
    private final Matrix4f sceneProjection = new Matrix4f();
    private final Matrix4f sceneProjectionInverse = new Matrix4f();
    private final Matrix4f previousSceneProjection = new Matrix4f();
    private final Matrix4d sceneProjectionInverseExact = new Matrix4d();
    private final Vector4f sceneDepthPlanes = new Vector4f();

    public Vector4fc sceneDepthPlanes() {
        return this.sceneDepthPlanes;
    }

    public Matrix4fc modelView() {
        return this.modelView;
    }

    public Matrix4fc modelViewInverse() {
        return this.modelViewInverse;
    }

    public void write(AvelFrameWriter frame, AvelFrameInput input, boolean hasHistory) {
        if (hasHistory) {
            rememberCurrentAsPrevious();
        }
        this.modelView.set(input.modelView);
        this.projection.set(input.projection);
        if (!hasHistory) {
            rememberCurrentAsPrevious();
        }
        this.modelViewInverse.set(this.modelView).invert();
        this.projectionInverse.set(this.projection).invert();
        frame.mat4("gbufferModelView", this.modelView);
        frame.mat4("gbufferModelViewInverse", this.modelViewInverse);
        frame.mat4("gbufferPreviousModelView", this.previousModelView);
        frame.mat4("gbufferProjection", this.projection);
        frame.mat4("gbufferProjectionInverse", this.projectionInverse);
        frame.mat4("gbufferPreviousProjection", this.previousProjection);
    }

    public void writeScene(AvelFrameWriter frame, float[] geometryDepthRange) {
        float near = this.projection.m32() / (this.projection.m22() - 1.0f);
        float far = this.projection.m32() / (this.projection.m22() + 1.0f);
        this.sceneProjection.set(this.projection);
        if (geometryDepthRange != null) {
            float sceneFar = Math.max(far, geometryDepthRange[1]);
            this.sceneProjection.m22((sceneFar + near) / (near - sceneFar))
                    .m32(2.0f * sceneFar * near / (near - sceneFar));
            this.sceneDepthPlanes.set(near, far, geometryDepthRange[0], geometryDepthRange[1]);
            frame.vec4("avelSceneDepthPlanes", near, far, geometryDepthRange[0], geometryDepthRange[1]);
        }
        this.sceneProjectionInverse.set(this.sceneProjectionInverseExact.set(this.sceneProjection).invert());
        frame.mat4("avelSceneProjection", this.sceneProjection);
        frame.mat4("avelSceneProjectionInverse", this.sceneProjectionInverse);
        frame.mat4("avelScenePreviousProjection", this.previousSceneProjection);
    }

    private void rememberCurrentAsPrevious() {
        this.previousModelView.set(this.modelView);
        this.previousProjection.set(this.projection);
        this.previousSceneProjection.set(this.sceneProjection);
    }
}
