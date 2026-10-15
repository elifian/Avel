package dev.elifian.chaoslumen.common.runtime.uniform.view;

import static dev.elifian.chaoslumen.common.runtime.uniform.world.LumenCelestialUniforms.DEGREES_TO_RADIANS;

import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenCelestialUniforms;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3dc;
import org.joml.Vector3f;

public final class LumenShadowMatrices {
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
    private static final float QUARTER_TURN = 0.25f;
    private static final float THREE_QUARTER_TURN = 0.75f;
    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float LOOK_DOWN_DEGREES = 90.0f;

    private final float sunPathRotationRadians;
    private final float shadowIntervalSize;
    private final IntSupplier geometryShadowReach;
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f modelViewInverse = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f projectionInverse = new Matrix4f();
    private final Vector3f lightDirection = new Vector3f();
    private final Matrix4f renderedModelView = new Matrix4f();
    private final Matrix4f renderedProjection = new Matrix4f();
    private final LumenShadowReuse reuse;
    private double renderedCameraX;
    private double renderedCameraY;
    private double renderedCameraZ;
    private boolean hasRenderedShadowMap;
    private float orthoDistance;
    private float orthoNearPlane;
    private float orthoFarPlane;
    private int projectedRenderDistance;
    private int projectedLevelHeight;

    public LumenShadowMatrices(LumenPackConstants constants, float sunPathRotationDegrees,
            IntSupplier geometryShadowReach, LumenShadowReuse reuse) {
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

    public boolean write(LumenFrameWriter frame, LumenCelestialUniforms celestial, LumenViewMatrices view,
            Vector3dc cameraPosition, boolean isShadowFrame) {
        boolean drawsShadowMap = isShadowFrame || !this.hasRenderedShadowMap;
        if (drawsShadowMap) {
            followRenderDistance();
            computeModelView(celestial, view, cameraPosition);
            if (this.hasRenderedShadowMap && this.reuse.keeps(Minecraft.getInstance().level,
                    isSameView(cameraPosition))) {
                drawsShadowMap = false;
            } else {
                this.renderedModelView.set(this.modelView);
                this.renderedProjection.set(this.projection);
                this.renderedCameraX = cameraPosition.x();
                this.renderedCameraY = cameraPosition.y();
                this.renderedCameraZ = cameraPosition.z();
                this.hasRenderedShadowMap = true;
            }
        }
        if (!drawsShadowMap) {
            this.modelView.set(this.renderedModelView).translate((float) (cameraPosition.x() - this.renderedCameraX),
                    (float) (cameraPosition.y() - this.renderedCameraY),
                    (float) (cameraPosition.z() - this.renderedCameraZ));
        }
        this.modelViewInverse.set(this.modelView).invert();
        frame.mat4("shadowModelView", this.modelView);
        frame.mat4("shadowModelViewInverse", this.modelViewInverse);
        frame.mat4("shadowProjection", this.projection);
        frame.mat4("shadowProjectionInverse", this.projectionInverse);
        return drawsShadowMap;
    }

    private boolean isSameView(Vector3dc cameraPosition) {
        return cameraPosition.x() == this.renderedCameraX && cameraPosition.y() == this.renderedCameraY
                && cameraPosition.z() == this.renderedCameraZ && this.modelView.equals(this.renderedModelView, SUN_DRIFT_TOLERANCE)
                && this.projection.equals(this.renderedProjection);
    }

    private void computeModelView(LumenCelestialUniforms celestial, LumenViewMatrices view,
            Vector3dc cameraPosition) {
        this.modelView.identity();
        if (celestial.isShadowLightOverridden()) {
            lookAlongOverriddenLight(celestial, view);
        } else {
            rotateTowardsCelestialLight(celestial.shadowAngle());
        }
        snapToShadowInterval(cameraPosition);
    }

    private void setUpProjection(LumenPackConstants constants) {
        float shadowMapFov = constants.number("shadowMapFov", -1.0f);
        if (shadowMapFov > 0.0f) {
            this.projection.setPerspective(shadowMapFov * DEGREES_TO_RADIANS, 1.0f, PERSPECTIVE_NEAR_PLANE,
                    PERSPECTIVE_FAR_PLANE);
            this.projectionInverse.set(this.projection).invert();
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
        float farPlane = this.orthoFarPlane == RENDER_DISTANCE_PLANE ? renderDistance
                : Math.max(this.orthoFarPlane, levelHeight);
        this.projection.setOrtho(-this.orthoDistance, this.orthoDistance, -this.orthoDistance, this.orthoDistance,
                nearPlane, farPlane);
        this.projectionInverse.set(this.projection).invert();
    }

    private void lookAlongOverriddenLight(LumenCelestialUniforms celestial, LumenViewMatrices view) {
        view.modelViewInverse().transformDirection(celestial.shadowLightPosition(), this.lightDirection).normalize();
        boolean isLightPolar = Math.abs(this.lightDirection.z) > POLAR_LIGHT_THRESHOLD;
        float upY = isLightPolar ? 1.0f : 0.0f;
        float upZ = isLightPolar ? 0.0f : -1.0f;
        this.modelView.lookAlong(-this.lightDirection.x, -this.lightDirection.y, -this.lightDirection.z,
                0.0f, upY, upZ);
    }

    private void rotateTowardsCelestialLight(float shadowAngle) {
        float shadowSkyAngle = offsetByThreeQuarterTurns(shadowAngle);
        this.modelView.rotateX(LOOK_DOWN_DEGREES * DEGREES_TO_RADIANS)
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
        this.modelView.translate((float) cameraPosition.x() % interval - halfInterval,
                (float) cameraPosition.y() % interval - halfInterval,
                (float) cameraPosition.z() % interval - halfInterval);
    }
}
