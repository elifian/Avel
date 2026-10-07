package dev.elifian.chaoslumen.common.api.chunk;

import java.util.Objects;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Where moving geometry (a ship, a contraption, a physics-driven block group) appears this frame and where it
 * appeared the frame before.
 *
 * <p>Both matrices work in absolute level coordinates, in double precision because moving geometry often lives far
 * from the camera (Valkyrien Skies keeps ships millions of blocks away in its shipyard): {@link #model()} maps the
 * position the geometry is stored at (its block positions) to the position it is shown at this frame,
 * {@link #previousModel()} maps the same stored position to where it was shown in the previous frame. Pass the same
 * matrix twice for geometry that moved this frame for the first time.</p>
 *
 * <p>A {@link #moving moving} transform is applied by ChaosLumen: the draw submits stored geometry with its vertex
 * positions relative to {@link #drawOrigin()} (by default the camera, as Minecraft draws the world) and every pack
 * program sees it moved by {@code model}, in the gbuffers and in the shadow pass. An {@link #alreadyMoved alreadyMoved}
 * transform describes geometry the mod has already placed with its own matrices (a {@code PoseStack} holding the
 * model); ChaosLumen then leaves the positions alone and only supplies the motion between the frames.</p>
 *
 * <p>Pack programs see the transform as the {@code LumenFrame} members {@code lumenChunkModel} (the model folded into
 * the model-view, relative to the camera; already part of {@code gl_ModelViewMatrix}), {@code lumenChunkMotion}
 * (maps a camera-relative position of this frame, as packs compute from {@code gbufferModelViewInverse}, to the
 * position relative to {@code previousCameraPosition} one frame ago, for reprojection with
 * {@code gbufferPreviousModelView}; a plain translation by {@code cameraPosition - previousCameraPosition} for still
 * geometry) and {@code lumenChunkTransformed} (1 while a transform is active). {@code gbufferModelView} always stays
 * the camera's.</p>
 *
 * @param model         stored level position to the position shown this frame
 * @param previousModel stored level position to the position shown in the previous frame
 * @param drawOrigin    level position the draw's vertex positions are relative to, or {@code null} for the camera;
 *                      ignored by already moved transforms
 * @param isAlreadyMoved whether the geometry is drawn at {@code model} already
 */
public record LumenChunkTransform(Matrix4dc model, Matrix4dc previousModel, Vector3dc drawOrigin,
        boolean isAlreadyMoved) {
    public LumenChunkTransform {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(previousModel, "previousModel");
        model = new Matrix4d(model);
        previousModel = new Matrix4d(previousModel);
        drawOrigin = drawOrigin == null ? null : new Vector3d(drawOrigin);
    }

    /** Geometry ChaosLumen moves by {@code model}; its vertex positions are relative to the camera. */
    public static LumenChunkTransform moving(Matrix4dc model, Matrix4dc previousModel) {
        return new LumenChunkTransform(model, previousModel, null, false);
    }

    /**
     * Geometry ChaosLumen moves by {@code model}; its vertex positions are relative to {@code drawOrigin}, a level
     * position in stored coordinates near the geometry (keeps float vertex positions precise for far geometry).
     */
    public static LumenChunkTransform moving(Matrix4dc model, Matrix4dc previousModel, Vector3dc drawOrigin) {
        return new LumenChunkTransform(model, previousModel, Objects.requireNonNull(drawOrigin, "drawOrigin"),
                false);
    }

    /** Geometry the mod already draws at {@code model}; ChaosLumen only supplies the motion since the last frame. */
    public static LumenChunkTransform alreadyMoved(Matrix4dc model, Matrix4dc previousModel) {
        return new LumenChunkTransform(model, previousModel, null, true);
    }

    /** Whether the draw's vertex positions are relative to the camera. */
    public boolean isDrawnRelativeToCamera() {
        return this.drawOrigin == null;
    }
}
