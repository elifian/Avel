package dev.elifian.chaoslumen.common.api.light;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.ChaosLumen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Dynamic point lights that tint block light without remeshing chunks. Each frame, the nearest MAX_VISIBLE_LIGHTS are
 * uploaded for terrain, entities, items, and particles.
 */
@ChaosApi.Since("0.1.0")
public interface LumenLights {
    /** Brightest block light level. */
    int MAX_LIGHT_LEVEL = 15;

    /** Lights uploaded per frame; farther ones are skipped. */
    int MAX_VISIBLE_LIGHTS = 64;

    /** Shader declarations for querying dynamic lights from an injection. */
    ResourceLocation GLSL_FUNCTIONS = ChaosLumen.id("shaders/light/dynamic_lights.glsl");

    /** Adds an owned light at a fixed world position. */
    LumenLightHandle add(String owner, LumenLight light);

    /** Adds a light that follows an entity and disappears when that entity leaves the level. */
    LumenLightHandle attach(String owner, Entity entity, LumenLight light);

    /** Removes every light owned by owner. */
    void removeAll(String owner);

    /** Number of lights currently registered. */
    int count();
}
