package dev.elifian.avel.common.api.chunk;

import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Current and previous transforms for moving geometry. Matrices use absolute level coordinates; drawOrigin is null
 * for camera-relative vertices, and isAlreadyMoved means the caller already applied model.
 *
 * @param model stored position to displayed position this frame
 * @param previousModel stored position to displayed position in the previous frame
 * @param drawOrigin vertex origin, or null for the camera
 * @param isAlreadyMoved whether model is already applied
 */
@ChaosApi.Since("0.1.0")
public record AvelChunkTransform(Matrix4dc model, Matrix4dc previousModel, Vector3dc drawOrigin,
        boolean isAlreadyMoved) {
    public AvelChunkTransform {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(previousModel, "previousModel");
        model = new Matrix4d(model);
        previousModel = new Matrix4d(previousModel);
        drawOrigin = drawOrigin == null ? null : new Vector3d(drawOrigin);
    }

    /** Moving geometry whose vertices are camera-relative. */
    public static AvelChunkTransform moving(Matrix4dc model, Matrix4dc previousModel) {
        return new AvelChunkTransform(model, previousModel, null, false);
    }

    /**
     * Moving geometry whose vertices use a nearby level-space origin to preserve precision.
     */
    public static AvelChunkTransform moving(Matrix4dc model, Matrix4dc previousModel, Vector3dc drawOrigin) {
        return new AvelChunkTransform(model, previousModel, Objects.requireNonNull(drawOrigin, "drawOrigin"),
                false);
    }

    /** Geometry already positioned by the caller; Avel supplies motion history only. */
    public static AvelChunkTransform alreadyMoved(Matrix4dc model, Matrix4dc previousModel) {
        return new AvelChunkTransform(model, previousModel, null, true);
    }

    public boolean isDrawnRelativeToCamera() {
        return this.drawOrigin == null;
    }
}
