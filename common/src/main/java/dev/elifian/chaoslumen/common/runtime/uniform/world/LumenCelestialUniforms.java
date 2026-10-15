package dev.elifian.chaoslumen.common.runtime.uniform.world;

import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenViewMatrices;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class LumenCelestialUniforms {
    public static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180.0);
    private static final float CELESTIAL_DISTANCE = 100.0f;
    private static final float MIN_OVERRIDE_DIRECTION_LENGTH = 1.0e-6f;
    private static final float QUARTER_TURN = 0.25f;
    private static final float HALF_TURN = 0.5f;
    private static final float THREE_QUARTER_TURN = 0.75f;
    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float SKY_ROTATION_DEGREES = -90.0f;

    private final LumenSceneControlImpl scene;
    private final LumenSkySunUniforms skySun;
    private final float sunPathRotationRadians;
    private final Matrix4f celestialRotation = new Matrix4f();
    private final Vector3f sunPosition = new Vector3f();
    private final Vector3f moonPosition = new Vector3f();
    private final Vector3f upPosition = new Vector3f();
    private final Vector3f worldDirection = new Vector3f();
    private float shadowAngle;
    private boolean isDay;
    private boolean isShadowLightOverridden;

    public LumenCelestialUniforms(LumenSceneControlImpl scene, float sunPathRotationDegrees) {
        this.scene = scene;
        this.skySun = new LumenSkySunUniforms(scene);
        this.sunPathRotationRadians = sunPathRotationDegrees * DEGREES_TO_RADIANS;
    }

    public float shadowAngle() {
        return this.shadowAngle;
    }

    public boolean isShadowLightOverridden() {
        return this.isShadowLightOverridden;
    }

    public Vector3fc shadowLightPosition() {
        return this.isDay ? this.sunPosition : this.moonPosition;
    }

    public void write(LumenFrameWriter frame, ClientLevel level, float partialTick, LumenViewMatrices view) {
        int worldTime = this.scene.applyInt(LumenSceneValue.WORLD_TIME, level == null ? 0 : vanillaWorldTime(level));
        float skyAngle = skyAngle(level, partialTick, worldTime);
        float sunAngle = offsetByQuarterTurn(skyAngle);
        this.isDay = sunAngle <= HALF_TURN;
        this.shadowAngle = this.isDay ? sunAngle : sunAngle - HALF_TURN;
        placeSunAndMoon(view, skyAngle);
        view.modelView().transformDirection(0.0f, CELESTIAL_DISTANCE, 0.0f, this.upPosition);

        frame.integer("worldTime", worldTime);
        frame.integer("moonPhase", level == null ? this.scene.applyInt(LumenSceneValue.MOON_PHASE, 0)
                : level.getMoonPhase());
        frame.scalar("sunAngle", sunAngle);
        frame.scalar("shadowAngle", this.shadowAngle);
        writePosition(frame, "sunPosition", this.sunPosition);
        writePosition(frame, "moonPosition", this.moonPosition);
        writePosition(frame, "shadowLightPosition", shadowLightPosition());
        writePosition(frame, "upPosition", this.upPosition);
        this.skySun.write(frame, sunAngle, this.sunPosition, this.celestialRotation);
    }

    private float skyAngle(ClientLevel level, float partialTick, int worldTime) {
        boolean isSkyAngleDrivenByWorldTime = this.scene.isOverridden(LumenSceneValue.WORLD_TIME)
                && !this.scene.isOverridden(LumenSceneValue.CELESTIAL_ANGLE);
        if (isSkyAngleDrivenByWorldTime) {
            return celestialAngleWithoutFixedTime(worldTime);
        }
        return level == null ? 0.0f : level.getTimeOfDay(partialTick);
    }

    private void placeSunAndMoon(LumenViewMatrices view, float skyAngle) {
        this.celestialRotation.set(view.modelView())
                .rotateY(SKY_ROTATION_DEGREES * DEGREES_TO_RADIANS)
                .rotateZ(this.sunPathRotationRadians)
                .rotateX(skyAngle * FULL_TURN_DEGREES * DEGREES_TO_RADIANS);
        this.celestialRotation.transformDirection(0.0f, CELESTIAL_DISTANCE, 0.0f, this.sunPosition);
        this.celestialRotation.transformDirection(0.0f, -CELESTIAL_DISTANCE, 0.0f, this.moonPosition);
        boolean isSunOverridden = applyDirectionOverride(LumenSceneValue.SUN_DIRECTION, this.sunPosition);
        boolean isMoonOverridden = applyDirectionOverride(LumenSceneValue.MOON_DIRECTION, this.moonPosition);
        if (isSunOverridden) {
            this.isDay = view.modelViewInverse().transformDirection(this.sunPosition, this.worldDirection).y >= 0.0f;
        }
        this.isShadowLightOverridden = this.isDay ? isSunOverridden : isMoonOverridden;
    }

    private boolean applyDirectionOverride(LumenSceneValue value, Vector3f viewPosition) {
        if (!this.scene.isOverridden(value)) {
            return false;
        }
        float[] direction = this.scene.applyVec3(value, new float[] {viewPosition.x, viewPosition.y, viewPosition.z});
        float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1]
                + direction[2] * direction[2]);
        if (length <= MIN_OVERRIDE_DIRECTION_LENGTH) {
            return false;
        }
        float scaleToCelestialDistance = CELESTIAL_DISTANCE / length;
        viewPosition.set(direction[0] * scaleToCelestialDistance, direction[1] * scaleToCelestialDistance,
                direction[2] * scaleToCelestialDistance);
        return true;
    }

    private static int vanillaWorldTime(ClientLevel level) {
        long dayTime = level.getDayTime();
        boolean reportsRealDayTime = Level.NETHER.equals(level.dimension()) || Level.END.equals(level.dimension());
        if (reportsRealDayTime) {
            return (int) (dayTime % LumenTimeUniforms.TICKS_PER_DAY);
        }
        return (int) level.dimensionType().fixedTime().orElse(dayTime % LumenTimeUniforms.TICKS_PER_DAY);
    }

    private static float celestialAngleWithoutFixedTime(long dayTime) {
        double phase = Mth.frac(dayTime / (double) LumenTimeUniforms.TICKS_PER_DAY - QUARTER_TURN);
        double eased = 0.5 - Math.cos(phase * Math.PI) / 2.0;
        return (float) (phase * 2.0 + eased) / 3.0f;
    }

    private static float offsetByQuarterTurn(float angle) {
        return angle < THREE_QUARTER_TURN ? angle + QUARTER_TURN : angle - THREE_QUARTER_TURN;
    }

    private static void writePosition(LumenFrameWriter frame, String name, Vector3fc position) {
        frame.vec3(name, position.x(), position.y(), position.z());
    }
}
