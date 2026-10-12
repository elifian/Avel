package dev.elifian.chaoslumen.common.runtime.chunk;

import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransform;
import java.nio.FloatBuffer;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

public final class LumenChunkDrawTransform {
    private static final LumenChunkMatrices MATRICES = new LumenChunkMatrices();
    private static final Vector3d CAMERA = new Vector3d();
    private static final Vector3d PREVIOUS_CAMERA = new Vector3d();
    private static final double SECTION_SIZE = 16.0;

    private static LumenChunkTransformRegistry registry;
    private static LumenChunkTransform selectedTransform;
    private static LumenChunkTransform sectionTransform;
    private static boolean hasCameraOfPreviousFrame;
    private static int revision;

    private LumenChunkDrawTransform() {
    }

    static void install(LumenChunkTransformRegistry transforms) {
        registry = transforms;
    }

    public static void beginFrame(double cameraX, double cameraY, double cameraZ) {
        if (hasCameraOfPreviousFrame) {
            PREVIOUS_CAMERA.set(CAMERA);
        } else {
            PREVIOUS_CAMERA.set(cameraX, cameraY, cameraZ);
        }
        CAMERA.set(cameraX, cameraY, cameraZ);
        hasCameraOfPreviousFrame = true;
        sectionTransform = null;
        if (registry != null) {
            registry.beginFrame();
        }
        recompose();
    }

    public static boolean isTransformed() {
        return selectedTransform != null;
    }

    public static Matrix4fc cameraRelativeModel() {
        return MATRICES.cameraRelativeModel();
    }

    public static Matrix4fc motion() {
        return MATRICES.motion();
    }

    public static int revision() {
        return revision;
    }

    public static boolean hasMovingGeometry() {
        return registry != null && registry.hasMovingGeometry();
    }

    public static boolean hasSectionProviders() {
        return registry != null && registry.hasProviders() && registry.current() == null;
    }

    public static boolean selectSectionAt(FloatBuffer cameraRelativeOrigin) {
        return selectSectionAt(cameraRelativeOrigin.get(0), cameraRelativeOrigin.get(1), cameraRelativeOrigin.get(2));
    }

    public static boolean selectSectionAt(double cameraRelativeX, double cameraRelativeY, double cameraRelativeZ) {
        if (!hasSectionProviders()) {
            return false;
        }
        return selectSection(sectionTransformAt(sectionCoordinate(cameraRelativeX + CAMERA.x),
                sectionCoordinate(cameraRelativeY + CAMERA.y), sectionCoordinate(cameraRelativeZ + CAMERA.z)));
    }

    public static LumenChunkTransform sectionTransformAt(int sectionX, int sectionY, int sectionZ) {
        return registry.sectionTransform(SectionPos.of(sectionX, sectionY, sectionZ));
    }

    public static boolean selectSection(LumenChunkTransform transform) {
        if (transform == sectionTransform) {
            return false;
        }
        sectionTransform = transform;
        recompose();
        return true;
    }

    public static boolean clearSection() {
        return selectSection(null);
    }

    static void scopeChanged() {
        recompose();
    }

    private static void recompose() {
        LumenChunkTransform scoped = registry == null ? null : registry.current();
        selectedTransform = scoped != null ? scoped : sectionTransform;
        if (selectedTransform == null) {
            MATRICES.composeStill(CAMERA, PREVIOUS_CAMERA);
        } else {
            MATRICES.compose(selectedTransform, CAMERA, PREVIOUS_CAMERA);
        }
        revision++;
    }

    private static int sectionCoordinate(double blockCoordinate) {
        return (int) Math.floor(Math.round(blockCoordinate) / SECTION_SIZE);
    }
}
