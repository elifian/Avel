package dev.elifian.chaoslumen.common.api.light;

import dev.elifian.chaoslumen.common.ChaosLumen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Dynamic point lights (projectiles, lasers, held or thrown light sources). Each frame the
 * {@value #MAX_VISIBLE_LIGHTS} lights nearest to the camera brighten the block light of terrain, entities, block
 * entities, items and particles in every pack and tint it with their colour through ChaosLib coloured light; no chunk
 * is remeshed. Render thread only.
 *
 * <p>Pack programs see the lights in the {@code LumenFrame} uniforms {@code lumenDynamicLightCount},
 * {@code lumenDynamicLightPositions[i]} (camera-relative position, radius in {@code w}) and
 * {@code lumenDynamicLightColors[i]} (linear colour, block light level in {@code w}). Injections can add
 * {@link #GLSL_FUNCTIONS} to their declarations and call {@code vec4 lumen_dynamicLight(vec3 playerPosition)} (colour
 * of the strongest light and its level in {@code w}) or {@code vec3 lumen_dynamicLightPlayerPosition(vec3 position)}
 * to turn a vertex-hook {@code lumen_position} into the player-space position the lights use.</p>
 */
public interface LumenLights {
    /** Brightest block light level. */
    int MAX_LIGHT_LEVEL = 15;

    /** Lights uploaded per frame; farther ones are skipped. */
    int MAX_VISIBLE_LIGHTS = 64;

    /** Declarations file with the dynamic light GLSL functions, for {@code LumenShaderInjection.Builder}. */
    ResourceLocation GLSL_FUNCTIONS = ChaosLumen.id("shaders/light/dynamic_lights.glsl");

    /** Adds a light at a fixed world position owned by {@code owner} (the mod id). */
    LumenLightHandle add(String owner, LumenLight light);

    /**
     * Adds a light that follows {@code entity} (interpolated with the frame's partial tick), offset by the light's
     * position; it is removed when the entity leaves the level.
     */
    LumenLightHandle attach(String owner, Entity entity, LumenLight light);

    /** Removes every light of {@code owner}. */
    void removeAll(String owner);

    /** Number of lights currently registered. */
    int count();
}
