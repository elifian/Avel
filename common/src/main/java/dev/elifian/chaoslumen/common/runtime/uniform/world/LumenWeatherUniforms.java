package dev.elifian.chaoslumen.common.runtime.uniform.world;

import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenSmoothedFloat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class LumenWeatherUniforms {
    private static final float CLOUD_HEIGHT_WITHOUT_LEVEL = 192.0f;
    private static final long CLOUD_TIME_WRAP_TICKS = 24_000_000L;
    private static final double CLOUD_TIME_PER_TICK = 0.03;
    private static final long NO_BOLT_SCAN_YET = Long.MIN_VALUE;

    private final LumenSceneControlImpl scene;
    private final float wetnessDecayRate;
    private final float drynessDecayRate;
    private final LumenSmoothedFloat wetness = new LumenSmoothedFloat();
    private final LumenSmoothedFloat puddleWetness = new LumenSmoothedFloat();
    private final Vector3d lightningBoltPosition = new Vector3d();
    private long lastBoltScanTick = NO_BOLT_SCAN_YET;
    private boolean hasLightningBolt;
    private ClientLevel skyColorLevel;
    private long skyColorTick;
    private Vec3 skyColor = Vec3.ZERO;

    public LumenWeatherUniforms(LumenSceneControlImpl scene, LumenPackConstants constants) {
        this.scene = scene;
        this.wetnessDecayRate = LumenSmoothedFloat.decayRateForHalfLife(constants.number("wetnessHalflife", 600.0f));
        this.drynessDecayRate = LumenSmoothedFloat.decayRateForHalfLife(constants.number("drynessHalflife", 200.0f));
    }

    public void reset() {
        this.wetness.reset();
        this.puddleWetness.reset();
        this.lastBoltScanTick = NO_BOLT_SCAN_YET;
        this.hasLightningBolt = false;
        this.skyColorLevel = null;
    }

    public void write(LumenFrameWriter frame, Minecraft minecraft, ClientLevel level, float partialTick,
            float frameSeconds, Vector3dc cameraPosition) {
        if (level == null) {
            writeWithoutLevel(frame, frameSeconds);
            return;
        }
        float rain = Mth.clamp(level.getRainLevel(partialTick), 0.0f, 1.0f);
        float thunder = Mth.clamp(level.getThunderLevel(partialTick), 0.0f, 1.0f);
        writePrecipitation(frame, rain, thunder, frameSeconds);
        writePuddleWetness(frame, rainReachingGround(level, rain, cameraPosition), frameSeconds);
        frame.scalar("cloudHeight", level.effects().getCloudHeight());
        frame.scalar("cloudTime", cloudTime(level, partialTick));
        writeSkyColor(frame, minecraft.getCameraEntity(), level, partialTick);
        scanForLightningBoltOncePerTick(level);
        writeLightningBolt(frame, cameraPosition);
    }

    private void writeWithoutLevel(LumenFrameWriter frame, float frameSeconds) {
        writePrecipitation(frame, 0.0f, 0.0f, frameSeconds);
        writePuddleWetness(frame, 0.0f, frameSeconds);
        frame.scalar("cloudHeight", CLOUD_HEIGHT_WITHOUT_LEVEL);
        frame.scalar("cloudTime", 0.0f);
        frame.vec3("skyColor", 0.0f, 0.0f, 0.0f);
        frame.vec4("lightningBoltPosition", 0.0f, 0.0f, 0.0f, 0.0f);
    }

    private void writePrecipitation(LumenFrameWriter frame, float rain, float thunder, float frameSeconds) {
        float smoothedWetness = this.wetness.update(rain, this.wetnessDecayRate, this.drynessDecayRate, frameSeconds);
        frame.scalar("rainStrength", rain);
        frame.scalar("wetness", this.scene.applyFloat(LumenSceneValue.WETNESS, smoothedWetness));
        frame.scalar("thunderStrength", thunder);
    }

    private void writePuddleWetness(LumenFrameWriter frame, float rainReachingGround, float frameSeconds) {
        float smoothedPuddles = this.puddleWetness.update(rainReachingGround, this.wetnessDecayRate,
                this.drynessDecayRate, frameSeconds);
        float puddles = this.scene.applyFloat(LumenSceneValue.PUDDLE_WETNESS, smoothedPuddles);
        frame.scalar("lumenPuddleWetness", Mth.clamp(puddles, 0.0f, 1.0f));
    }

    private static float rainReachingGround(ClientLevel level, float rain, Vector3dc cameraPosition) {
        BlockPos cameraBlock = BlockPos.containing(cameraPosition.x(), cameraPosition.y(), cameraPosition.z());
        Biome biome = level.getBiome(cameraBlock).value();
        boolean isRainBiome = biome.getPrecipitationAt(cameraBlock) == Biome.Precipitation.RAIN;
        return isRainBiome ? rain : 0.0f;
    }

    private static float cloudTime(ClientLevel level, float partialTick) {
        long wrappedGameTime = level.getGameTime() % CLOUD_TIME_WRAP_TICKS;
        return (float) ((wrappedGameTime + partialTick) * CLOUD_TIME_PER_TICK);
    }

    private void writeSkyColor(LumenFrameWriter frame, Entity cameraEntity, ClientLevel level, float partialTick) {
        if (cameraEntity == null) {
            frame.vec3("skyColor", 0.0f, 0.0f, 0.0f);
            return;
        }
        long tick = ChaosTicks.client();
        if (level != this.skyColorLevel || tick != this.skyColorTick) {
            this.skyColorLevel = level;
            this.skyColorTick = tick;
            Vec3 cameraPosition = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            this.skyColor = level.getSkyColor(cameraPosition, partialTick);
        }
        frame.vec3("skyColor", (float) this.skyColor.x, (float) this.skyColor.y, (float) this.skyColor.z);
    }

    private void scanForLightningBoltOncePerTick(ClientLevel level) {
        long tick = ChaosTicks.client();
        if (tick == this.lastBoltScanTick) {
            return;
        }
        this.lastBoltScanTick = tick;
        this.hasLightningBolt = findLightningBolt(level);
    }

    private boolean findLightningBolt(ClientLevel level) {
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof LightningBolt) {
                this.lightningBoltPosition.set(entity.getX(), entity.getY(), entity.getZ());
                return true;
            }
        }
        return false;
    }

    private void writeLightningBolt(LumenFrameWriter frame, Vector3dc cameraPosition) {
        if (!this.hasLightningBolt) {
            frame.vec4("lightningBoltPosition", 0.0f, 0.0f, 0.0f, 0.0f);
            return;
        }
        frame.vec4("lightningBoltPosition",
                (float) (this.lightningBoltPosition.x - cameraPosition.x()),
                (float) (this.lightningBoltPosition.y - cameraPosition.y()),
                (float) (this.lightningBoltPosition.z - cameraPosition.z()), 1.0f);
    }
}
