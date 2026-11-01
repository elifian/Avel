package dev.elifian.avel.common.runtime.chunk;

import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import java.nio.FloatBuffer;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

public final class AvelChunkDrawTransform {
    private static final AvelChunkMatrices MATRICES = new AvelChunkMatrices();
    private static final Vector3d CAMERA = new Vector3d();
    private static final Vector3d PREVIOUS_CAMERA = new Vector3d();
    private static final Vector3d SAVED_CAMERA = new Vector3d();
    private static final Vector3d SAVED_PREVIOUS_CAMERA = new Vector3d();
    private static final Vector3d REGION_CAMERA = new Vector3d();
    private static final double SECTION_SIZE = 16.0;

    private static AvelChunkTransformRegistry registry;
    private static AvelChunkTransform selectedTransform;
    private static AvelChunkTransform sectionTransform;
    private static boolean hasCameraOfPreviousFrame;
    private static boolean hadCameraOfPreviousFrame;
    private static boolean hasRegionCamera;
    private static int revision;

    private AvelChunkDrawTransform() {
    }

    static void install(AvelChunkTransformRegistry transforms) {
        registry = transforms;
    }

    public static void beginFrame(double cameraX, double cameraY, double cameraZ) {
        if (hasCameraOfPreviousFrame) PREVIOUS_CAMERA.set(CAMERA);
        else PREVIOUS_CAMERA.set(cameraX, cameraY, cameraZ);
        CAMERA.set(cameraX, cameraY, cameraZ);
        hasCameraOfPreviousFrame = true;
        sectionTransform = null;
        if (registry != null) registry.beginFrame();
        recompose();
    }

    public static void saveHistory() {
        SAVED_CAMERA.set(CAMERA);
        SAVED_PREVIOUS_CAMERA.set(PREVIOUS_CAMERA);
        hadCameraOfPreviousFrame = hasCameraOfPreviousFrame;
    }

    public static void beginRegion(double cameraX, double cameraY, double cameraZ) {
        saveHistory();
        if (hasRegionCamera) PREVIOUS_CAMERA.set(REGION_CAMERA);
        else PREVIOUS_CAMERA.set(cameraX, cameraY, cameraZ);
        CAMERA.set(cameraX, cameraY, cameraZ);
        REGION_CAMERA.set(cameraX, cameraY, cameraZ);
        hasRegionCamera = true;
        hasCameraOfPreviousFrame = true;
        sectionTransform = null;
        recompose();
    }

    public static void restoreHistory() {
        CAMERA.set(SAVED_CAMERA);
        PREVIOUS_CAMERA.set(SAVED_PREVIOUS_CAMERA);
        hasCameraOfPreviousFrame = hadCameraOfPreviousFrame;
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
        if (!hasSectionProviders()) return false;
        return selectSection(sectionTransformAt(sectionCoordinate(cameraRelativeX + CAMERA.x), sectionCoordinate(cameraRelativeY + CAMERA.y), sectionCoordinate(cameraRelativeZ + CAMERA.z)));
    }

    public static AvelChunkTransform sectionTransformAt(int sectionX, int sectionY, int sectionZ) {
        return registry.sectionTransform(SectionPos.of(sectionX, sectionY, sectionZ));
    }

    public static boolean selectSection(AvelChunkTransform transform) {
        if (transform == sectionTransform) return false;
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
        AvelChunkTransform scoped = registry == null ? null : registry.current();
        selectedTransform = scoped != null ? scoped : sectionTransform;
        if (selectedTransform == null) MATRICES.composeStill(CAMERA, PREVIOUS_CAMERA);
        else MATRICES.compose(selectedTransform, CAMERA, PREVIOUS_CAMERA);
        revision++;
    }

    private static int sectionCoordinate(double blockCoordinate) {
        return (int) Math.floor(Math.round(blockCoordinate) / SECTION_SIZE);
    }
}
