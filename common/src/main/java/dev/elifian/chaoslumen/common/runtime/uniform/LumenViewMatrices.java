package dev.elifian.chaoslumen.common.runtime.uniform;

import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

final class LumenViewMatrices {
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f modelViewInverse = new Matrix4f();
    private final Matrix4f previousModelView = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f projectionInverse = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();

    Matrix4fc modelView() {
        return this.modelView;
    }

    Matrix4fc modelViewInverse() {
        return this.modelViewInverse;
    }

    void write(LumenFrameWriter frame, LumenFrameInput input, boolean hasHistory) {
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

    private void rememberCurrentAsPrevious() {
        this.previousModelView.set(this.modelView);
        this.previousProjection.set(this.projection);
    }
}
