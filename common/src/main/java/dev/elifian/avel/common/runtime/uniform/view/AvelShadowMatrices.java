package dev.elifian.avel.common.runtime.uniform.view;

import static dev.elifian.avel.common.runtime.uniform.world.AvelCelestialUniforms.DEGREES_TO_RADIANS;

import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.world.AvelCelestialUniforms;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3dc;
import org.joml.Vector3f;

public final class AvelShadowMatrices {
    private static final float PERSPECTIVE_NEAR_PLANE = 0.05f;
    private static final float PERSPECTIVE_FAR_PLANE = 256.0f;
    private static final float DEFAULT_SHADOW_DISTANCE = 160.0f;
    private static final float DEFAULT_ORTHO_NEAR_PLANE = -100.05f;
    private static final float DEFAULT_ORTHO_FAR_PLANE = 156.0f;
    private static final float RENDER_DISTANCE_PLANE = -1.0f;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final float DEFAULT_SHADOW_INTERVAL_SIZE = 2.0f;
    private static final float POLAR_LIGHT_THRESHOLD = 0.999f;
    private static final float SUN_DRIFT_TOLERANCE = 0.001f;
    private static final double MAX_ANCHOR_DRIFT_SQUARED = 16.0 * 16.0;
    private static final float QUARTER_TURN = 0.25f;
    private static final float THREE_QUARTER_TURN = 0.75f;
    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float LOOK_DOWN_DEGREES = 90.0f;

    private final float sunPathRotationRadians;
    private final float shadowIntervalSize;
    private final IntSupplier geometryShadowReach;
    private final AvelShadowReuse reuse;
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f staticModelView = new Matrix4f();
    private final Matrix4f staticProjection = new Matrix4f();
    private final Matrix4f freshModelView = new Matrix4f();
    private final Matrix4f freshProjection = new Matrix4f();
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix3f freshRotation = new Matrix3f();
    private final Vector3f lightDirection = new Vector3f();
    private final AnchoredView cached = new AnchoredView();
    private final AnchoredView pending = new AnchoredView();
    private CacheUpdate cacheUpdate = CacheUpdate.DIRECT;
    private boolean isCacheValid;
    private double plannedCameraX;
    private double plannedCameraY;
    private double plannedCameraZ;
    private float orthoDistance;
    private float orthoNearPlane;
    private float orthoFarPlane;
    private int projectedRenderDistance;
    private int projectedLevelHeight;

    public AvelShadowMatrices(AvelPackConstants constants, float sunPathRotationDegrees, IntSupplier geometryShadowReach, AvelShadowReuse reuse) {
        this.sunPathRotationRadians = sunPathRotationDegrees * DEGREES_TO_RADIANS;
        this.shadowIntervalSize = constants.number("shadowIntervalSize", DEFAULT_SHADOW_INTERVAL_SIZE);
        this.geometryShadowReach = geometryShadowReach;
        this.reuse = reuse;
        setUpProjection(constants);
    }

    public Matrix4fc modelView() {
        return this.modelView;
    }

    public Matrix4fc projection() {
        return this.projection;
    }

    public Matrix4fc staticModelView() {
        return this.staticModelView;
    }

    public Matrix4fc staticProjection() {
        return this.staticProjection;
    }

    public CacheUpdate cacheUpdate() {
        return this.cacheUpdate;
    }

    public boolean write(AvelFrameWriter frame, AvelCelestialUniforms celestial, AvelViewMatrices view, Vector3dc cameraPosition, boolean isShadowFrame) {
        boolean drawsShadowMap = isShadowFrame || !this.cached.isSet;
        if (drawsShadowMap) {
            followRenderDistance();
            computeModelView(celestial, view, cameraPosition);
            this.plannedCameraX = cameraPosition.x();
            this.plannedCameraY = cameraPosition.y();
            this.plannedCameraZ = cameraPosition.z();
            this.cacheUpdate = planCacheUpdate(cameraPosition);
            selectMatrices(this.cacheUpdate, cameraPosition);
        } else {
            this.cached.anchorAt(cameraPosition, this.modelView, this.projection);
        }
        writeLiveMatrices(frame);
        return drawsShadowMap;
    }

    public void writeLiveMatrices(AvelFrameWriter frame) {
        writeMatrices(frame, this.modelView, this.projection);
    }

    public void writeStaticMatrices(AvelFrameWriter frame) {
        writeMatrices(frame, this.staticModelView, this.staticProjection);
    }

    public void commit(CacheUpdate performed) {
        switch (performed) {
            case DIRECT, FULL -> {
                this.cached.set(this.modelView, this.projection, this.plannedCameraX, this.plannedCameraY, this.plannedCameraZ);
                this.pending.isSet = false;
                this.isCacheValid = performed == CacheUpdate.FULL;
                this.reuse.rebuilt();
            }
            case FIRST_HALF -> {
                this.pending.set(this.staticModelView, this.staticProjection, this.plannedCameraX, this.plannedCameraY, this.plannedCameraZ);
                this.reuse.rebuilt();
            }
            case SECOND_HALF -> {
                this.cached.set(this.pending);
                this.pending.isSet = false;
            }
            case KEEP -> this.reuse.kept();
        }
    }

    public void reset() {
        this.cached.isSet = false;
        this.pending.isSet = false;
        this.isCacheValid = false;
    }

    public void disableCache() {
        this.reuse.disallow();
        this.pending.isSet = false;
        this.isCacheValid = false;
    }

    private CacheUpdate planCacheUpdate(Vector3dc cameraPosition) {
        this.reuse.plan();
        if (!this.reuse.isEnabled()) {
            return CacheUpdate.DIRECT;
        }
        if (!this.isCacheValid || !this.cached.isNear(cameraPosition)) {
            return CacheUpdate.FULL;
        }
        if (this.pending.isSet) {
            return this.pending.isNear(cameraPosition) ? CacheUpdate.SECOND_HALF : CacheUpdate.FULL;
        }
        if (this.reuse.isStale() || hasDrifted(cameraPosition)) {
            return CacheUpdate.FIRST_HALF;
        }
        return CacheUpdate.KEEP;
    }

    private boolean hasDrifted(Vector3dc cameraPosition) {
        double cellSize = this.shadowIntervalSize > 0.0f ? this.shadowIntervalSize : DEFAULT_SHADOW_INTERVAL_SIZE;
        return !this.freshProjection.equals(this.cached.projection)
                || !this.freshModelView.get3x3(this.freshRotation).equals(this.cached.rotation, SUN_DRIFT_TOLERANCE)
                || !this.cached.isInSameCell(cameraPosition, cellSize);
    }

    private void selectMatrices(CacheUpdate update, Vector3dc cameraPosition) {
        switch (update) {
            case DIRECT, FULL -> {
                this.modelView.set(this.freshModelView);
                this.projection.set(this.freshProjection);
            }
            case SECOND_HALF -> this.pending.anchorAt(cameraPosition, this.modelView, this.projection);
            case FIRST_HALF, KEEP -> this.cached.anchorAt(cameraPosition, this.modelView, this.projection);
        }
        boolean drawsFreshView = update == CacheUpdate.FIRST_HALF;
        this.staticModelView.set(drawsFreshView ? this.freshModelView : this.modelView);
        this.staticProjection.set(drawsFreshView ? this.freshProjection : this.projection);
    }

    private void writeMatrices(AvelFrameWriter frame, Matrix4fc shadowModelView, Matrix4fc shadowProjection) {
        frame.mat4("shadowModelView", shadowModelView);
        frame.mat4("shadowModelViewInverse", this.inverse.set(shadowModelView).invert());
        frame.mat4("shadowProjection", shadowProjection);
        frame.mat4("shadowProjectionInverse", this.inverse.set(shadowProjection).invert());
    }

    private void computeModelView(AvelCelestialUniforms celestial, AvelViewMatrices view, Vector3dc cameraPosition) {
        this.freshModelView.identity();
        if (celestial.isShadowLightOverridden()) {
            lookAlongOverriddenLight(celestial, view);
        } else {
            rotateTowardsCelestialLight(celestial.shadowAngle());
        }
        snapToShadowInterval(cameraPosition);
    }

    private void setUpProjection(AvelPackConstants constants) {
        float shadowMapFov = constants.number("shadowMapFov", -1.0f);
        if (shadowMapFov > 0.0f) {
            this.freshProjection.setPerspective(shadowMapFov * DEGREES_TO_RADIANS, 1.0f, PERSPECTIVE_NEAR_PLANE, PERSPECTIVE_FAR_PLANE);
            return;
        }
        this.orthoDistance = constants.number("shadowDistance", DEFAULT_SHADOW_DISTANCE);
        this.orthoNearPlane = constants.number("shadowNearPlane", DEFAULT_ORTHO_NEAR_PLANE);
        this.orthoFarPlane = constants.number("shadowFarPlane", DEFAULT_ORTHO_FAR_PLANE);
        setOrtho(0, 0);
        followRenderDistance();
    }

    private void followRenderDistance() {
        boolean followsRenderDistance = this.orthoNearPlane == RENDER_DISTANCE_PLANE
                || this.orthoFarPlane == RENDER_DISTANCE_PLANE;
        int renderDistance = followsRenderDistance
                ? Math.max(Minecraft.getInstance().options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK,
                        this.geometryShadowReach.getAsInt())
                : 0;
        ClientLevel level = Minecraft.getInstance().level;
        int levelHeight = this.orthoFarPlane == DEFAULT_ORTHO_FAR_PLANE && level != null ? level.getHeight() : 0;
        if (renderDistance != this.projectedRenderDistance || levelHeight != this.projectedLevelHeight) {
            this.projectedRenderDistance = renderDistance;
            this.projectedLevelHeight = levelHeight;
            setOrtho(renderDistance, levelHeight);
        }
    }

    private void setOrtho(int renderDistance, int levelHeight) {
        float nearPlane = this.orthoNearPlane == RENDER_DISTANCE_PLANE ? -renderDistance : this.orthoNearPlane;
        float farPlane = this.orthoFarPlane == RENDER_DISTANCE_PLANE ? renderDistance : Math.max(this.orthoFarPlane, levelHeight);
        this.freshProjection.setOrtho(-this.orthoDistance, this.orthoDistance, -this.orthoDistance, this.orthoDistance, nearPlane, farPlane);
    }

    private void lookAlongOverriddenLight(AvelCelestialUniforms celestial, AvelViewMatrices view) {
        view.modelViewInverse().transformDirection(celestial.shadowLightPosition(), this.lightDirection).normalize();
        boolean isLightPolar = Math.abs(this.lightDirection.z) > POLAR_LIGHT_THRESHOLD;
        float upY = isLightPolar ? 1.0f : 0.0f;
        float upZ = isLightPolar ? 0.0f : -1.0f;
        this.freshModelView.lookAlong(-this.lightDirection.x, -this.lightDirection.y, -this.lightDirection.z, 0.0f, upY, upZ);
    }

    private void rotateTowardsCelestialLight(float shadowAngle) {
        float shadowSkyAngle = offsetByThreeQuarterTurns(shadowAngle);
        this.freshModelView.rotateX(LOOK_DOWN_DEGREES * DEGREES_TO_RADIANS)
                .rotateZ(shadowSkyAngle * -FULL_TURN_DEGREES * DEGREES_TO_RADIANS)
                .rotateX(this.sunPathRotationRadians);
    }

    private static float offsetByThreeQuarterTurns(float angle) {
        return angle < QUARTER_TURN ? angle + THREE_QUARTER_TURN : angle - QUARTER_TURN;
    }

    private void snapToShadowInterval(Vector3dc cameraPosition) {
        float interval = this.shadowIntervalSize;
        if (interval == 0.0f) {
            return;
        }
        float halfInterval = interval / 2.0f;
        this.freshModelView.translate((float) cameraPosition.x() % interval - halfInterval,
                (float) cameraPosition.y() % interval - halfInterval,
                (float) cameraPosition.z() % interval - halfInterval);
    }

    public enum CacheUpdate {
        DIRECT,
        FULL,
        FIRST_HALF,
        SECOND_HALF,
        KEEP
    }

    private static final class AnchoredView {
        private final Matrix4f modelView = new Matrix4f();
        private final Matrix4f projection = new Matrix4f();
        private final Matrix3f rotation = new Matrix3f();
        private double cameraX;
        private double cameraY;
        private double cameraZ;
        private boolean isSet;

        void set(Matrix4fc shadowModelView, Matrix4fc shadowProjection, double x, double y, double z) {
            this.modelView.set(shadowModelView);
            this.projection.set(shadowProjection);
            shadowModelView.get3x3(this.rotation);
            this.cameraX = x;
            this.cameraY = y;
            this.cameraZ = z;
            this.isSet = true;
        }

        void set(AnchoredView view) {
            set(view.modelView, view.projection, view.cameraX, view.cameraY, view.cameraZ);
        }

        void anchorAt(Vector3dc cameraPosition, Matrix4f shadowModelView, Matrix4f shadowProjection) {
            shadowModelView.set(this.modelView).translate((float) (cameraPosition.x() - this.cameraX), (float) (cameraPosition.y() - this.cameraY), (float) (cameraPosition.z() - this.cameraZ));
            shadowProjection.set(this.projection);
        }

        boolean isNear(Vector3dc cameraPosition) {
            double x = cameraPosition.x() - this.cameraX;
            double y = cameraPosition.y() - this.cameraY;
            double z = cameraPosition.z() - this.cameraZ;
            return x * x + y * y + z * z <= MAX_ANCHOR_DRIFT_SQUARED;
        }

        boolean isInSameCell(Vector3dc cameraPosition, double cellSize) {
            return snapped(cameraPosition.x(), cellSize) == snapped(this.cameraX, cellSize)
                    && snapped(cameraPosition.y(), cellSize) == snapped(this.cameraY, cellSize)
                    && snapped(cameraPosition.z(), cellSize) == snapped(this.cameraZ, cellSize);
        }

        private static double snapped(double coordinate, double cellSize) {
            return coordinate - coordinate % cellSize;
        }
    }
}
