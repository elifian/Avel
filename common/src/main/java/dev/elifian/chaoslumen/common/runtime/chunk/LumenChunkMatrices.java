package dev.elifian.chaoslumen.common.runtime.chunk;

import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransform;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3dc;

public final class LumenChunkMatrices {
    private final Matrix4d composition = new Matrix4d();
    private final Matrix4d inverseModel = new Matrix4d();
    private final Matrix4f cameraRelativeModel = new Matrix4f();
    private final Matrix4f motion = new Matrix4f();

    public Matrix4fc cameraRelativeModel() {
        return this.cameraRelativeModel;
    }

    public Matrix4fc motion() {
        return this.motion;
    }

    public void composeStill(Vector3dc camera, Vector3dc previousCamera) {
        this.cameraRelativeModel.identity();
        this.motion.translation((float) (camera.x() - previousCamera.x()), (float) (camera.y() - previousCamera.y()),
                (float) (camera.z() - previousCamera.z()));
    }

    public void compose(LumenChunkTransform transform, Vector3dc camera, Vector3dc previousCamera) {
        composeCameraRelativeModel(transform, camera);
        composeMotion(transform, camera, previousCamera);
    }

    private void composeCameraRelativeModel(LumenChunkTransform transform, Vector3dc camera) {
        if (transform.isAlreadyMoved()) {
            this.cameraRelativeModel.identity();
            return;
        }
        Vector3dc drawOrigin = transform.isDrawnRelativeToCamera() ? camera : transform.drawOrigin();
        this.composition.translation(-camera.x(), -camera.y(), -camera.z())
                .mul(transform.model())
                .translate(drawOrigin.x(), drawOrigin.y(), drawOrigin.z());
        this.cameraRelativeModel.set(this.composition);
    }

    private void composeMotion(LumenChunkTransform transform, Vector3dc camera, Vector3dc previousCamera) {
        transform.model().invert(this.inverseModel);
        this.composition.translation(-previousCamera.x(), -previousCamera.y(), -previousCamera.z())
                .mul(transform.previousModel())
                .mul(this.inverseModel)
                .translate(camera.x(), camera.y(), camera.z());
        this.motion.set(this.composition);
    }
}
