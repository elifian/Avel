package dev.elifian.chaoslumen.common.runtime.uniform.view;

import static dev.elifian.chaoslumen.common.runtime.uniform.world.LumenCelestialUniforms.DEGREES_TO_RADIANS;

import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenSmoothedFloat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;

public final class LumenEyeUniforms {
    private static final int BRIGHTNESS_PER_LIGHT_LEVEL = 16;
    private static final float MAX_EYE_BRIGHTNESS = 240.0f;
    private static final float NORMALIZED_SKY_BRIGHTNESS_DECAY_RATE = 5.0f;

    private final float eyeBrightnessDecayRate;
    private final LumenSceneControlImpl scene;
    private final LumenSmoothedFloat smoothedBlockBrightness = new LumenSmoothedFloat();
    private final LumenSmoothedFloat smoothedSkyBrightness = new LumenSmoothedFloat();
    private final LumenSmoothedFloat smoothedNormalizedSkyBrightness = new LumenSmoothedFloat();
    private final Vector3d eyePosition = new Vector3d();
    private final Vector3f viewVector = new Vector3f();
    private final BlockPos.MutableBlockPos eyeBlock = new BlockPos.MutableBlockPos();

    public LumenEyeUniforms(LumenPackConstants constants, LumenSceneControlImpl scene) {
        this.eyeBrightnessDecayRate = LumenSmoothedFloat.decayRateForHalfLife(
                constants.number("eyeBrightnessHalflife", 10.0f));
        this.scene = scene;
    }

    public void reset() {
        this.smoothedBlockBrightness.reset();
        this.smoothedSkyBrightness.reset();
    }

    public void write(LumenFrameWriter frame, Entity cameraEntity, ClientLevel level, float partialTick,
            float frameSeconds, Vector3dc cameraPosition) {
        if (cameraEntity == null) {
            writeWithoutCameraEntity(frame, cameraPosition);
            writeEyeBrightness(frame, 0, 0, frameSeconds);
            return;
        }
        interpolateEyePosition(cameraEntity, partialTick);
        writeEyePosition(frame, cameraPosition);
        writeViewVectors(frame, cameraEntity, partialTick);
        if (level == null) {
            writeEyeBrightness(frame, 0, 0, frameSeconds);
            return;
        }
        this.eyeBlock.set(Mth.floor(this.eyePosition.x), Mth.floor(this.eyePosition.y), Mth.floor(this.eyePosition.z));
        int blockBrightness = level.getBrightness(LightLayer.BLOCK, this.eyeBlock) * BRIGHTNESS_PER_LIGHT_LEVEL;
        int skyBrightness = level.getBrightness(LightLayer.SKY, this.eyeBlock) * BRIGHTNESS_PER_LIGHT_LEVEL;
        writeEyeBrightness(frame, blockBrightness, skyBrightness, frameSeconds);
    }

    private static void writeWithoutCameraEntity(LumenFrameWriter frame, Vector3dc cameraPosition) {
        frame.vec3("eyePosition", (float) cameraPosition.x(), (float) cameraPosition.y(), (float) cameraPosition.z());
        frame.vec3("relativeEyePosition", 0.0f, 0.0f, 0.0f);
        frame.scalar("eyeAltitude", (float) cameraPosition.y());
        frame.vec3("playerLookVector", 0.0f, 0.0f, 0.0f);
        frame.vec3("playerBodyVector", 0.0f, 0.0f, 0.0f);
    }

    private void interpolateEyePosition(Entity cameraEntity, float partialTick) {
        this.eyePosition.set(
                Mth.lerp(partialTick, cameraEntity.xo, cameraEntity.getX()),
                Mth.lerp(partialTick, cameraEntity.yo, cameraEntity.getY()) + cameraEntity.getEyeHeight(),
                Mth.lerp(partialTick, cameraEntity.zo, cameraEntity.getZ()));
    }

    private void writeEyePosition(LumenFrameWriter frame, Vector3dc cameraPosition) {
        Vector3d eye = this.eyePosition;
        frame.vec3("eyePosition", (float) eye.x, (float) eye.y, (float) eye.z);
        frame.vec3("relativeEyePosition", (float) (cameraPosition.x() - eye.x),
                (float) (cameraPosition.y() - eye.y), (float) (cameraPosition.z() - eye.z));
        frame.scalar("eyeAltitude", (float) eye.y);
    }

    private void writeViewVectors(LumenFrameWriter frame, Entity cameraEntity, float partialTick) {
        if (cameraEntity instanceof LivingEntity) {
            setViewVector(cameraEntity.getViewXRot(partialTick), cameraEntity.getViewYRot(partialTick));
            frame.vec3("playerLookVector", this.viewVector.x, this.viewVector.y, this.viewVector.z);
        } else {
            frame.vec3("playerLookVector", 0.0f, 0.0f, 0.0f);
        }
        setViewVector(cameraEntity.getXRot(), cameraEntity.getYRot());
        frame.vec3("playerBodyVector", this.viewVector.x, this.viewVector.y, this.viewVector.z);
    }

    private void setViewVector(float pitchDegrees, float yawDegrees) {
        float pitch = pitchDegrees * DEGREES_TO_RADIANS;
        float yaw = -yawDegrees * DEGREES_TO_RADIANS;
        float horizontalLength = Mth.cos(pitch);
        this.viewVector.set(Mth.sin(yaw) * horizontalLength, -Mth.sin(pitch), Mth.cos(yaw) * horizontalLength);
    }

    private void writeEyeBrightness(LumenFrameWriter frame, int blockBrightness, int skyBrightness,
            float frameSeconds) {
        int smoothedBlock =
                (int) this.smoothedBlockBrightness.update(blockBrightness, this.eyeBrightnessDecayRate, frameSeconds);
        int smoothedSky =
                (int) this.smoothedSkyBrightness.update(skyBrightness, this.eyeBrightnessDecayRate, frameSeconds);
        float normalizedSky = this.smoothedNormalizedSkyBrightness.update(
                skyBrightness / MAX_EYE_BRIGHTNESS, NORMALIZED_SKY_BRIGHTNESS_DECAY_RATE, frameSeconds);
        if (this.scene.isOverridden(LumenSceneValue.CAVE_FOG)) {
            skyBrightness = Math.round(skyLightOfCaveFog(skyBrightness / MAX_EYE_BRIGHTNESS) * MAX_EYE_BRIGHTNESS);
            smoothedSky = Math.round(skyLightOfCaveFog(smoothedSky / MAX_EYE_BRIGHTNESS) * MAX_EYE_BRIGHTNESS);
            normalizedSky = skyLightOfCaveFog(normalizedSky);
        }
        frame.ivec2("eyeBrightness", blockBrightness, skyBrightness);
        frame.ivec2("eyeBrightnessSmooth", smoothedBlock, smoothedSky);
        frame.scalar("lumenEyeBrightnessM", normalizedSky);
    }

    private float skyLightOfCaveFog(float normalizedSkyLight) {
        float caveFog = this.scene.applyFloat(LumenSceneValue.CAVE_FOG, 1.0f - normalizedSkyLight);
        return 1.0f - Mth.clamp(caveFog, 0.0f, 1.0f);
    }
}
