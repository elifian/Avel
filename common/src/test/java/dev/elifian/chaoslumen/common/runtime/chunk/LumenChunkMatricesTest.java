package dev.elifian.chaoslumen.common.runtime.chunk;

import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransform;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class LumenChunkMatricesTest {
    private static final float EPSILON = 1.0e-3F;
    private static final Vector3d CAMERA = new Vector3d(100.0, 64.0, -200.0);
    private static final Vector3d PREVIOUS_CAMERA = new Vector3d(99.0, 64.0, -200.5);

    private final LumenChunkMatrices matrices = new LumenChunkMatrices();

    @Test
    void cameraRelativeRotation() {
        Matrix4d model = new Matrix4d().rotateY(Math.PI / 2.0);
        this.matrices.compose(LumenChunkTransform.moving(model, model), CAMERA, PREVIOUS_CAMERA);
        assertPosition(-297.0, 2.0, 99.0, this.matrices.cameraRelativeModel().transformPosition(new Vector3f(1.0F, 2.0F, 3.0F)));
    }

    @Test
    void drawOriginModel() {
        Vector3d origin = new Vector3d(28_000_000.0, 0.0, 28_000_000.0);
        Matrix4d model = new Matrix4d().translation(1010.0, 70.0, -1990.0).rotateY(Math.PI / 2.0).translate(-origin.x, -origin.y, -origin.z);
        this.matrices.compose(LumenChunkTransform.moving(model, model, origin), CAMERA, PREVIOUS_CAMERA);
        assertPosition(922.0, 7.0, -1797.0, this.matrices.cameraRelativeModel().transformPosition(new Vector3f(7.0F, 1.0F, 12.0F)));
    }

    @Test
    void motionTranslates() {
        Matrix4d model = new Matrix4d().translation(5.0, 0.0, 0.0);
        Matrix4d previousModel = new Matrix4d().translation(3.0, 0.0, 0.0);
        this.matrices.compose(LumenChunkTransform.alreadyMoved(model, previousModel), CAMERA, PREVIOUS_CAMERA);
        assertPosition(3.0, 3.0, 9.5, this.matrices.motion().transformPosition(new Vector3f(4.0F, 3.0F, 9.0F)));
        assertPosition(4.0, 3.0, 9.0, this.matrices.cameraRelativeModel().transformPosition(new Vector3f(4.0F, 3.0F, 9.0F)));
    }

    @Test
    void motionRotates() {
        Matrix4d model = new Matrix4d().translation(5.0, 0.0, 0.0).rotateY(Math.PI / 2.0);
        Matrix4d previousModel = new Matrix4d().translation(3.0, 0.0, 0.0);
        Vector3d origin = new Vector3d();
        this.matrices.compose(LumenChunkTransform.alreadyMoved(model, previousModel), origin, origin);
        assertPosition(0.0, 2.0, -4.0, this.matrices.motion().transformPosition(new Vector3f(1.0F, 2.0F, 3.0F)));
    }

    @Test
    void stillMotion() {
        this.matrices.composeStill(CAMERA, PREVIOUS_CAMERA);
        assertPosition(6.0, -2.0, 3.5, this.matrices.motion().transformPosition(new Vector3f(5.0F, -2.0F, 3.0F)));
        assertPosition(5.0, -2.0, 3.0, this.matrices.cameraRelativeModel().transformPosition(new Vector3f(5.0F, -2.0F, 3.0F)));
    }

    private static void assertPosition(double x, double y, double z, Vector3f actual) {
        assertEquals(x, actual.x, EPSILON);
        assertEquals(y, actual.y, EPSILON);
        assertEquals(z, actual.z, EPSILON);
    }
}
