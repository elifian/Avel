package dev.elifian.chaoslumen.common.runtime.chunk;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

public final class LumenBufferMotion {
    private static final double STILL_EPSILON = 1.0E-3;
    private static final float SAME_VIEW_EPSILON = 1.0e-5f;

    private Map<Object, Matrix4d> current = new IdentityHashMap<>();
    private Map<Object, Matrix4d> previous = new IdentityHashMap<>();
    private final ArrayDeque<Matrix4d> spareModels = new ArrayDeque<>();
    private final Matrix4f cameraView = new Matrix4f();
    private final Matrix4d cameraViewInverse = new Matrix4d();
    private final Matrix4d drawModelView = new Matrix4d();
    private final Matrix4d composition = new Matrix4d();
    private final Matrix4f motion = new Matrix4f();
    private final Vector3d camera = new Vector3d();
    private final Vector3d previousCamera = new Vector3d();
    private boolean hasCamera;

    public void beginFrame(Matrix4fc cameraView, double cameraX, double cameraY, double cameraZ) {
        this.spareModels.addAll(this.previous.values());
        this.previous.clear();
        Map<Object, Matrix4d> drawnLastFrame = this.current;
        this.current = this.previous;
        this.previous = drawnLastFrame;
        if (this.hasCamera) {
            this.previousCamera.set(this.camera);
        } else {
            this.previousCamera.set(cameraX, cameraY, cameraZ);
        }
        this.camera.set(cameraX, cameraY, cameraZ);
        this.hasCamera = true;
        this.cameraView.set(cameraView);
        this.cameraViewInverse.set(cameraView).invert();
    }

    public Matrix4fc motionOf(Object buffer, Matrix4fc modelView, FloatBuffer chunkOffset) {
        Matrix4d model = this.spareModels.isEmpty() ? new Matrix4d() : this.spareModels.pop();
        model.translation(this.camera).mul(this.cameraViewInverse).mul(this.drawModelView.set(modelView));
        if (chunkOffset != null) {
            model.translate(chunkOffset.get(0), chunkOffset.get(1), chunkOffset.get(2));
        }
        Matrix4d replaced = this.current.put(buffer, model);
        if (replaced != null) {
            this.spareModels.push(replaced);
        }
        Matrix4d last = this.previous.get(buffer);
        if (last == null) {
            last = model;
        }
        boolean isInCameraSpace = this.cameraView.equals(modelView, SAME_VIEW_EPSILON);
        if (isInCameraSpace && last.equals(model, STILL_EPSILON)) {
            return null;
        }
        this.composition.translation(-this.previousCamera.x, -this.previousCamera.y, -this.previousCamera.z)
                .mul(last)
                .mul(model.invert(this.drawModelView))
                .translate(this.camera);
        return this.motion.set(this.composition);
    }
}
