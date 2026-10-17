package dev.elifian.avel.common.api.light;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.Avel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Dynamic point lights that tint block light without remeshing chunks. Each frame, the nearest MAX_VISIBLE_LIGHTS are
 * uploaded for terrain, entities, items, and particles.
 */
@ChaosApi.Since("0.1.0")
public interface AvelLights {
    /** Brightest block light level. */
    int MAX_LIGHT_LEVEL = 15;

    /** Lights uploaded per frame; farther ones are skipped. */
    int MAX_VISIBLE_LIGHTS = 64;

    /** Shader declarations for querying dynamic lights from an injection. */
    ResourceLocation GLSL_FUNCTIONS = Avel.id("shaders/light/dynamic_lights.glsl");

    /** Adds an owned light at a fixed world position. */
    AvelLightHandle add(String owner, AvelLight light);

    /** Adds a light that follows an entity and disappears when that entity leaves the level. */
    AvelLightHandle attach(String owner, Entity entity, AvelLight light);

    /** Removes every light owned by owner. */
    void removeAll(String owner);

    /** Number of lights currently registered. */
    int count();
}
