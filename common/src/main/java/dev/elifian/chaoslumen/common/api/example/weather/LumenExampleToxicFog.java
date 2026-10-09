package dev.elifian.chaoslumen.common.api.example.weather;

import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Example {@code toxic_fog}: in swamps and mangrove swamps the fog turns thick and green and the sky takes a sickly
 * tint. The biome is checked once per game tick ({@link LumenListener#levelTicked}); entering a swamp sets fading
 * scene overrides, leaving it clears them, so the change blends over 4 s either way. The fog and sky colours apply
 * to vanilla too; the fog density multiplier needs a pack.
 */
public final class LumenExampleToxicFog implements LumenExample, LumenListener {
    private static final String OWNER = "chaoslumen:example_toxic_fog";
    private static final Duration BLEND = Duration.ofSeconds(4);

    private static final Vector3fc TOXIC_FOG_COLOR = new Vector3f(0.30f, 0.42f, 0.12f);
    private static final Vector3fc TOXIC_SKY_COLOR = new Vector3f(0.40f, 0.55f, 0.25f);
    private static final float TOXIC_FOG_DENSITY = 4.0f;

    private LumenApi api;
    private boolean isInSwamp;

    @Override
    public String id() {
        return "toxic_fog";
    }

    @Override
    public void enable(LumenApi api) {
        this.api = api;
        api.registerOwner(OWNER);
        api.registerListener(this);
    }

    @Override
    public void disable(LumenApi api) {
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
        LumenOverride toxic = LumenOverride.of(OWNER).fading(BLEND, BLEND);
        this.api.sceneControl().setVec3(toxic, LumenSceneValue.FOG_COLOR, TOXIC_FOG_COLOR);
        this.api.sceneControl().setVec3(toxic, LumenSceneValue.SKY_COLOR, TOXIC_SKY_COLOR);
        this.api.sceneControl().setFloat(toxic, LumenSceneValue.FOG_DENSITY, TOXIC_FOG_DENSITY);
    }

    private static boolean isSwamp(Holder<Biome> biome) {
        return biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP);
    }
}
