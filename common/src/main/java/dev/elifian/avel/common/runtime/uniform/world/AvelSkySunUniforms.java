package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class AvelSkySunUniforms {
    private static final float FULL_GLOW = 1.0f;
    private static final float NO_GLOW = 0.0f;
    private static final float SUNRISE_ANGLE = 0.0f;
    private static final float NOON_ANGLE = 0.25f;
    private static final float SUNSET_ANGLE = 0.5f;
    private static final float NO_TURN = 0.0f;
    private static final float MIRROR_DISTANCE_FACTOR = 2.0f;
    private static final float TURNS_TO_RADIANS = (float) (2.0 * Math.PI);

    private final AvelSceneControlImpl scene;
    private final Matrix4f inverseCelestialRotation = new Matrix4f();
    private final Matrix4f sinkRotation = new Matrix4f();
    private final Vector3f skySunPosition = new Vector3f();

    AvelSkySunUniforms(AvelSceneControlImpl scene) {
        this.scene = scene;
    }

    void write(AvelFrameWriter frame, float sunAngle, Vector3fc sunPosition, Matrix4fc celestialRotation) {
        float glow = Mth.clamp(this.scene.applyFloat(AvelSceneValue.SUN_GLOW, FULL_GLOW), NO_GLOW, FULL_GLOW);
        float sinkTurns = turnsToMirrorBelowNearerHorizon(sunAngle) * (FULL_GLOW - glow);
        Vector3fc skySunPosition = sinkTurns == NO_TURN ? sunPosition
                : sinkAlongSunPath(sunPosition, celestialRotation, sinkTurns);
        frame.scalar("avelSunGlow", glow);
        frame.scalar("avelSkySunAngle", Mth.frac(sunAngle + sinkTurns));
        frame.vec3("avelSkySunPosition", skySunPosition.x(), skySunPosition.y(), skySunPosition.z());
    }

    private static float turnsToMirrorBelowNearerHorizon(float sunAngle) {
        boolean isSunDown = sunAngle > SUNSET_ANGLE;
        if (isSunDown) {
            return NO_TURN;
        }
        float nearerHorizonAngle = sunAngle < NOON_ANGLE ? SUNRISE_ANGLE : SUNSET_ANGLE;
        return MIRROR_DISTANCE_FACTOR * (nearerHorizonAngle - sunAngle);
    }

    private Vector3fc sinkAlongSunPath(Vector3fc sunPosition, Matrix4fc celestialRotation, float sinkTurns) {
        celestialRotation.invert(this.inverseCelestialRotation);
        this.sinkRotation.set(celestialRotation)
                .rotateX(sinkTurns * TURNS_TO_RADIANS)
                .mul(this.inverseCelestialRotation);
        return this.sinkRotation.transformDirection(sunPosition, this.skySunPosition);
    }
}
