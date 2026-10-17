package dev.elifian.avel.common.api.example.weather;

import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.example.AvelExample;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class AvelExampleToxicFog implements AvelExample, AvelListener {
    private static final String OWNER = "avel:example_toxic_fog";
    private static final Duration BLEND = Duration.ofSeconds(4);

    private static final Vector3fc TOXIC_FOG_COLOR = new Vector3f(0.30f, 0.42f, 0.12f);
    private static final Vector3fc TOXIC_SKY_COLOR = new Vector3f(0.40f, 0.55f, 0.25f);
    private static final float TOXIC_FOG_DENSITY = 4.0f;

    private AvelApi api;
    private boolean isInSwamp;

    @Override
    public String id() {
        return "toxic_fog";
    }

    @Override
    public void enable(AvelApi api) {
        this.api = api;
        api.registerOwner(OWNER);
        api.registerListener(this);
    }

    @Override
    public void disable(AvelApi api) {
        api.unregisterListener(this);
        api.clearOverrides(OWNER);
        this.isInSwamp = false;
    }

    @Override
    public void levelTicked(ClientLevel level) {
        LocalPlayer player = Minecraft.getInstance().player;
        boolean isInSwampNow = player != null && isSwamp(level.getBiome(player.blockPosition()));
        if (isInSwampNow == this.isInSwamp) {
            return;
        }
        this.isInSwamp = isInSwampNow;
        if (isInSwampNow) {
            thickenFog();
        } else {
            this.api.clearOverrides(OWNER);
        }
    }

    private void thickenFog() {
        AvelOverride toxic = AvelOverride.of(OWNER).fading(BLEND, BLEND);
        this.api.sceneControl().setVec3(toxic, AvelSceneValue.FOG_COLOR, TOXIC_FOG_COLOR);
        this.api.sceneControl().setVec3(toxic, AvelSceneValue.SKY_COLOR, TOXIC_SKY_COLOR);
        this.api.sceneControl().setFloat(toxic, AvelSceneValue.FOG_DENSITY, TOXIC_FOG_DENSITY);
    }

    private static boolean isSwamp(Holder<Biome> biome) {
        return biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP);
    }
}
