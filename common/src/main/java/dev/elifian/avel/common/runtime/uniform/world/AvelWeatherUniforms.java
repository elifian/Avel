package dev.elifian.avel.common.runtime.uniform.world;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.AvelSmoothedFloat;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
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
//#if MC >= 26.3
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//$$ import org.joml.Vector3fc;
//#endif

public final class AvelWeatherUniforms {
    private static final float CLOUD_HEIGHT_WITHOUT_LEVEL = 192.0f;
    private static final long CLOUD_TIME_WRAP_TICKS = 24_000_000L;
    private static final double CLOUD_TIME_PER_TICK = 0.03;
    private static final long NO_BOLT_SCAN_YET = Long.MIN_VALUE;

    private final AvelSceneControlImpl scene;
    private final float wetnessDecayRate;
    private final float drynessDecayRate;
    private final AvelSmoothedFloat wetness = new AvelSmoothedFloat();
    private final AvelSmoothedFloat puddleWetness = new AvelSmoothedFloat();
    private final Vector3d lightningBoltPosition = new Vector3d();
    private long lastBoltScanTick = NO_BOLT_SCAN_YET;
    private boolean hasLightningBolt;
    private ClientLevel skyColorLevel;
    private long skyColorTick;
    private Vec3 skyColor = Vec3.ZERO;

    public AvelWeatherUniforms(AvelSceneControlImpl scene, AvelPackConstants constants) {
        this.scene = scene;
        this.wetnessDecayRate = AvelSmoothedFloat.decayRateForHalfLife(constants.number("wetnessHalflife", 600.0f));
        this.drynessDecayRate = AvelSmoothedFloat.decayRateForHalfLife(constants.number("drynessHalflife", 200.0f));
    }

    public void reset() {
        this.wetness.reset();
        this.puddleWetness.reset();
        this.lastBoltScanTick = NO_BOLT_SCAN_YET;
        this.hasLightningBolt = false;
        this.skyColorLevel = null;
    }

    public void write(AvelFrameWriter frame, Minecraft minecraft, ClientLevel level, float partialTick, float frameSeconds, Vector3dc cameraPosition) {
        if (level == null) {
            writeWithoutLevel(frame, frameSeconds);
            return;
        }
        float rain = Mth.clamp(level.getRainLevel(partialTick), 0.0f, 1.0f);
        float thunder = Mth.clamp(level.getThunderLevel(partialTick), 0.0f, 1.0f);
        writePrecipitation(frame, rain, thunder, frameSeconds);
        writePuddleWetness(frame, rainReachingGround(level, rain, cameraPosition), frameSeconds);
        //#if MC >= 26.3
        //$$ frame.scalar("cloudHeight", minecraft.gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.CLOUD_HEIGHT, partialTick));
        //#else
        frame.scalar("cloudHeight", level.effects().getCloudHeight());
        //#endif
        frame.scalar("cloudTime", cloudTime(level, partialTick));
        writeSkyColor(frame, minecraft.getCameraEntity(), level, partialTick);
        scanForLightningBoltOncePerTick(level);
        writeLightningBolt(frame, cameraPosition);
    }

    public void writeRegion(AvelFrameWriter frame, Minecraft minecraft, ClientLevel level, float partialTick, Vec3 cameraPosition) {
        float rain = Mth.clamp(level.getRainLevel(partialTick), 0.0f, 1.0f);
        frame.scalar("rainStrength", rain);
        frame.scalar("wetness", this.scene.applyFloat(AvelSceneValue.WETNESS, rain));
        frame.scalar("thunderStrength", Mth.clamp(level.getThunderLevel(partialTick), 0.0f, 1.0f));
        float puddles = this.scene.applyFloat(AvelSceneValue.PUDDLE_WETNESS, rainReachingGround(level, rain, new Vector3d(cameraPosition.x, cameraPosition.y, cameraPosition.z)));
        frame.scalar("avelPuddleWetness", Mth.clamp(puddles, 0.0f, 1.0f));
        //#if MC >= 26.3
        //$$ frame.scalar("cloudHeight", minecraft.gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.CLOUD_HEIGHT, partialTick));
        //#else
        frame.scalar("cloudHeight", level.effects().getCloudHeight());
        //#endif
        frame.scalar("cloudTime", cloudTime(level, partialTick));
        Vec3 skyColor = vanillaSkyColor(level, cameraPosition, partialTick);
        frame.vec3("skyColor", (float) skyColor.x, (float) skyColor.y, (float) skyColor.z);
        frame.vec4("lightningBoltPosition", 0.0f, 0.0f, 0.0f, 0.0f);
    }

    private void writeWithoutLevel(AvelFrameWriter frame, float frameSeconds) {
        writePrecipitation(frame, 0.0f, 0.0f, frameSeconds);
        writePuddleWetness(frame, 0.0f, frameSeconds);
        frame.scalar("cloudHeight", CLOUD_HEIGHT_WITHOUT_LEVEL);
        frame.scalar("cloudTime", 0.0f);
        frame.vec3("skyColor", 0.0f, 0.0f, 0.0f);
        frame.vec4("lightningBoltPosition", 0.0f, 0.0f, 0.0f, 0.0f);
    }

    private void writePrecipitation(AvelFrameWriter frame, float rain, float thunder, float frameSeconds) {
        float smoothedWetness = this.wetness.update(rain, this.wetnessDecayRate, this.drynessDecayRate, frameSeconds);
        frame.scalar("rainStrength", rain);
        frame.scalar("wetness", this.scene.applyFloat(AvelSceneValue.WETNESS, smoothedWetness));
        frame.scalar("thunderStrength", thunder);
    }

    private void writePuddleWetness(AvelFrameWriter frame, float rainReachingGround, float frameSeconds) {
        float smoothedPuddles = this.puddleWetness.update(rainReachingGround, this.wetnessDecayRate, this.drynessDecayRate, frameSeconds);
        float puddles = this.scene.applyFloat(AvelSceneValue.PUDDLE_WETNESS, smoothedPuddles);
        frame.scalar("avelPuddleWetness", Mth.clamp(puddles, 0.0f, 1.0f));
    }

    private static float rainReachingGround(ClientLevel level, float rain, Vector3dc cameraPosition) {
        BlockPos cameraBlock = BlockPos.containing(cameraPosition.x(), cameraPosition.y(), cameraPosition.z());
        Biome biome = level.getBiome(cameraBlock).value();
        //#if MC >= 26.3
        //$$ boolean isRainBiome = biome.getPrecipitationAt(cameraBlock, level.getSeaLevel()) == Biome.Precipitation.RAIN;
        //#else
        boolean isRainBiome = biome.getPrecipitationAt(cameraBlock) == Biome.Precipitation.RAIN;
        //#endif
        return isRainBiome ? rain : 0.0f;
    }

    private static float cloudTime(ClientLevel level, float partialTick) {
        long wrappedGameTime = level.getGameTime() % CLOUD_TIME_WRAP_TICKS;
        return (float) ((wrappedGameTime + partialTick) * CLOUD_TIME_PER_TICK);
    }

    private void writeSkyColor(AvelFrameWriter frame, Entity cameraEntity, ClientLevel level, float partialTick) {
        if (cameraEntity == null) {
            frame.vec3("skyColor", 0.0f, 0.0f, 0.0f);
            return;
        }
        long tick = ChaosTicks.client();
        if (level != this.skyColorLevel || tick != this.skyColorTick) {
            this.skyColorLevel = level;
            this.skyColorTick = tick;
            this.skyColor = vanillaSkyColor(level, partialTick);
        }
        frame.vec3("skyColor", (float) this.skyColor.x, (float) this.skyColor.y, (float) this.skyColor.z);
    }

    private void scanForLightningBoltOncePerTick(ClientLevel level) {
        long tick = ChaosTicks.client();
        if (tick == this.lastBoltScanTick) return;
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

    private void writeLightningBolt(AvelFrameWriter frame, Vector3dc cameraPosition) {
        if (!this.hasLightningBolt) {
            frame.vec4("lightningBoltPosition", 0.0f, 0.0f, 0.0f, 0.0f);
            return;
        }
        frame.vec4("lightningBoltPosition", (float) (this.lightningBoltPosition.x - cameraPosition.x()), (float) (this.lightningBoltPosition.y - cameraPosition.y()), (float) (this.lightningBoltPosition.z - cameraPosition.z()), 1.0f);
    }

//#if MC >= 26.3
    //$$ private static Vec3 vanillaSkyColor(ClientLevel level, Vec3 position, float partialTick) {
        //$$ return vanillaSkyColor(level, partialTick);
    //$$ }
//$$
    //$$ private static Vec3 vanillaSkyColor(ClientLevel level, float partialTick) {
        //$$ Vector3fc color = Minecraft.getInstance().gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_COLOR, partialTick);
        //$$ return new Vec3(color.x(), color.y(), color.z());
    //$$ }
//#else
    private static Vec3 vanillaSkyColor(ClientLevel level, Vec3 position, float partialTick) {
        return level.getSkyColor(position, partialTick);
    }

    private static Vec3 vanillaSkyColor(ClientLevel level, float partialTick) {
        return vanillaSkyColor(level, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), partialTick);
    }
//#endif
}
