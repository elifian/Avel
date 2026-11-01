package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.view.AvelViewMatrices;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
//#if MC >= 26.3
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//#endif

public final class AvelCelestialUniforms {
    public static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180.0);
    private static final float CELESTIAL_DISTANCE = 100.0f;
    private static final float MIN_OVERRIDE_DIRECTION_LENGTH = 1.0e-6f;
    private static final float QUARTER_TURN = 0.25f;
    private static final float HALF_TURN = 0.5f;
    private static final float THREE_QUARTER_TURN = 0.75f;
    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float SKY_ROTATION_DEGREES = -90.0f;

    private final AvelSceneControlImpl scene;
    private final AvelSkySunUniforms skySun;
    private final float sunPathRotationRadians;
    private final Matrix4f celestialRotation = new Matrix4f();
    private final Vector3f sunPosition = new Vector3f();
    private final Vector3f moonPosition = new Vector3f();
    private final Vector3f upPosition = new Vector3f();
    private final Vector3f worldDirection = new Vector3f();
    private float shadowAngle;
    private boolean isDay;
    private boolean isShadowLightOverridden;

    public AvelCelestialUniforms(AvelSceneControlImpl scene, float sunPathRotationDegrees) {
        this.scene = scene;
        this.skySun = new AvelSkySunUniforms(scene);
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

    public void write(AvelFrameWriter frame, ClientLevel level, float partialTick, AvelViewMatrices view) {
        int worldTime = this.scene.applyInt(AvelSceneValue.WORLD_TIME, level == null ? 0 : vanillaWorldTime(level));
        float skyAngle = skyAngle(level, partialTick, worldTime);
        float sunAngle = offsetByQuarterTurn(skyAngle);
        this.isDay = sunAngle <= HALF_TURN;
        this.shadowAngle = this.isDay ? sunAngle : sunAngle - HALF_TURN;
        placeSunAndMoon(view, skyAngle);
        view.modelView().transformDirection(0.0f, CELESTIAL_DISTANCE, 0.0f, this.upPosition);

        frame.integer("worldTime", worldTime);
        frame.integer("moonPhase", moonPhase(level, partialTick));
        frame.scalar("sunAngle", sunAngle);
        frame.scalar("shadowAngle", this.shadowAngle);
        writePosition(frame, "sunPosition", this.sunPosition);
        writePosition(frame, "moonPosition", this.moonPosition);
        writePosition(frame, "shadowLightPosition", shadowLightPosition());
        writePosition(frame, "upPosition", this.upPosition);
        this.skySun.write(frame, sunAngle, this.sunPosition, this.celestialRotation);
    }

    private int moonPhase(ClientLevel level, float partialTick) {
        if (level == null) return this.scene.applyInt(AvelSceneValue.MOON_PHASE, 0);
        //#if MC >= 26.3
        //$$ return Minecraft.getInstance().gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.MOON_PHASE, partialTick).index();
        //#else
        return level.getMoonPhase();
        //#endif
    }

    private float skyAngle(ClientLevel level, float partialTick, int worldTime) {
        boolean isSkyAngleDrivenByWorldTime = this.scene.isOverridden(AvelSceneValue.WORLD_TIME) && !this.scene.isOverridden(AvelSceneValue.CELESTIAL_ANGLE);
        if (isSkyAngleDrivenByWorldTime) return celestialAngleWithoutFixedTime(worldTime);
        //#if MC >= 26.3
        //$$ return level == null ? 0.0f : Minecraft.getInstance().gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partialTick) / FULL_TURN_DEGREES;
        //#else
        return level == null ? 0.0f : level.getTimeOfDay(partialTick);
        //#endif
    }

    private void placeSunAndMoon(AvelViewMatrices view, float skyAngle) {
        this.celestialRotation.set(view.modelView())
                .rotateY(SKY_ROTATION_DEGREES * DEGREES_TO_RADIANS)
                .rotateZ(this.sunPathRotationRadians)
                .rotateX(skyAngle * FULL_TURN_DEGREES * DEGREES_TO_RADIANS);
        this.celestialRotation.transformDirection(0.0f, CELESTIAL_DISTANCE, 0.0f, this.sunPosition);
        this.celestialRotation.transformDirection(0.0f, -CELESTIAL_DISTANCE, 0.0f, this.moonPosition);
        boolean isSunOverridden = applyDirectionOverride(AvelSceneValue.SUN_DIRECTION, this.sunPosition);
        boolean isMoonOverridden = applyDirectionOverride(AvelSceneValue.MOON_DIRECTION, this.moonPosition);
        if (isSunOverridden) {
            this.isDay = view.modelViewInverse().transformDirection(this.sunPosition, this.worldDirection).y >= 0.0f;
        }
        this.isShadowLightOverridden = this.isDay ? isSunOverridden : isMoonOverridden;
    }

    private boolean applyDirectionOverride(AvelSceneValue value, Vector3f viewPosition) {
        if (!this.scene.isOverridden(value)) return false;
        float[] direction = this.scene.applyVec3(value, new float[] {viewPosition.x, viewPosition.y, viewPosition.z});
        float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
        if (length <= MIN_OVERRIDE_DIRECTION_LENGTH) return false;
        float scaleToCelestialDistance = CELESTIAL_DISTANCE / length;
        viewPosition.set(direction[0] * scaleToCelestialDistance, direction[1] * scaleToCelestialDistance, direction[2] * scaleToCelestialDistance);
        return true;
    }

    private static float celestialAngleWithoutFixedTime(long dayTime) {
        double phase = Mth.frac(dayTime / (double) AvelTimeUniforms.TICKS_PER_DAY - QUARTER_TURN);
        double eased = 0.5 - Math.cos(phase * Math.PI) / 2.0;
        return (float) (phase * 2.0 + eased) / 3.0f;
    }

    private static float offsetByQuarterTurn(float angle) {
        return angle < THREE_QUARTER_TURN ? angle + QUARTER_TURN : angle - THREE_QUARTER_TURN;
    }

    private static void writePosition(AvelFrameWriter frame, String name, Vector3fc position) {
        frame.vec3(name, position.x(), position.y(), position.z());
    }

//#if MC >= 26.3
    //$$ private static int vanillaWorldTime(ClientLevel level) {
        //$$ boolean reportsOverworldTime = Level.NETHER.equals(level.dimension()) || Level.END.equals(level.dimension());
        //$$ long dayTime = reportsOverworldTime ? level.getOverworldClockTime() : level.getDefaultClockTime();
        //$$ return (int) (dayTime % AvelTimeUniforms.TICKS_PER_DAY);
    //$$ }
//#else
    private static int vanillaWorldTime(ClientLevel level) {
        long dayTime = level.getDayTime();
        boolean reportsRealDayTime = Level.NETHER.equals(level.dimension()) || Level.END.equals(level.dimension());
        if (reportsRealDayTime) return (int) (dayTime % AvelTimeUniforms.TICKS_PER_DAY);
        return (int) level.dimensionType().fixedTime().orElse(dayTime % AvelTimeUniforms.TICKS_PER_DAY);
    }
//#endif
}
