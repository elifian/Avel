package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Scene values shared by vanilla and the active pack. Renderer ownership remains separate in LumenElementControl.
 */
@ChaosApi.Since("0.1.0")
public enum LumenSceneValue {
    /** vec3 sky colour (vanilla ClientLevel.getSkyColor, pack skyColor). */
    SKY_COLOR(Type.VEC3),
    /** vec3 fog and clear colour (vanilla fog colour, pack fogColor). */
    FOG_COLOR(Type.VEC3),
    /** float fog density multiplier applied to the pack's fogDensity; pack only. */
    FOG_DENSITY(Type.FLOAT),
    /** vec3 normalised view-space direction towards the sun (sunPosition); pack only. */
    SUN_DIRECTION(Type.VEC3),
    /** vec3 normalised view-space direction towards the moon (moonPosition); pack only. */
    MOON_DIRECTION(Type.VEC3),
    /**
     * float celestial angle 0..1 (vanilla getTimeOfDay: 0 = noon, 0.5 = midnight): rotates vanilla's
     * sun, moon and stars and drives the pack's sunAngle, shadowAngle, sunPosition,
     * moonPosition and shadowLightPosition. Blending wraps around the shorter way.
     */
    CELESTIAL_ANGLE(Type.FLOAT),
    /** vec3 tint multiplied into the sun sprite (vanilla and pack-drawn) and exposed as lumenSunColor. */
    SUN_COLOR(Type.VEC3),
    /** vec3 tint multiplied into the moon sprite (vanilla and pack-drawn) and exposed as lumenMoonColor. */
    MOON_COLOR(Type.VEC3),
    /**
     * Pack sun strength from zero to one. Lower values move the sun used by sky and fullscreen programs below the
     * nearest horizon, fading glare, daylight sky, shafts, and lens effects. Geometry programs and the shadow map keep
     * the real sun position, although packs that light terrain in deferred passes may also lose that sunlight.
     */
    SUN_GLOW(Type.FLOAT),
    /** Texture of the sun sprite (single image, vanilla textures/environment/sun.png layout). */
    SUN_TEXTURE(Type.TEXTURE),
    /** Texture of the moon sprite (4x2 phase atlas, vanilla textures/environment/moon_phases.png layout). */
    MOON_TEXTURE(Type.TEXTURE),
    /** int moon phase 0..7 (vanilla moon sprite, pack moonPhase). */
    MOON_PHASE(Type.INT),
    /** float star brightness 0..1 (vanilla ClientLevel.getStarBrightness). */
    STAR_BRIGHTNESS(Type.FLOAT),
    /** float cloud layer height in blocks (vanilla clouds, pack cloudHeight). */
    CLOUD_HEIGHT(Type.FLOAT),
    /** vec3 cloud colour (vanilla ClientLevel.getCloudColor, reaches pack cloud programs as vertex colour). */
    CLOUD_COLOR(Type.VEC3),
    /** float rain strength 0..1 (client Level.getRainLevel, pack rainStrength). */
    RAIN_STRENGTH(Type.FLOAT),
    /** float thunder strength 0..1 (client Level.getThunderLevel, pack thunderStrength). */
    THUNDER_STRENGTH(Type.FLOAT),
    /** float wetness 0..1 (wetness); pack only. */
    WETNESS(Type.FLOAT),
    /** int world time in ticks (worldTime); pack only. */
    WORLD_TIME(Type.INT),
    /** float ambient light level (ambientLight); pack only. */
    AMBIENT_LIGHT(Type.FLOAT),
    /** float night vision 0..1 (nightVision); pack only. */
    NIGHT_VISION(Type.FLOAT),
    /** float blindness 0..1 (blindness); pack only. */
    BLINDNESS(Type.FLOAT),
    /**
     * Strength of coloured block-light injections. One leaves their tint unchanged; zero disables it.
     */
    BLOCK_LIGHT_TINT(Type.FLOAT),
    /** Final-image exposure multiplier from zero to two. One leaves the image unchanged. Pack only. */
    EXPOSURE(Type.FLOAT),
    /**
     * float distance in blocks where fog starts (vanilla RenderSystem fog start after
     * FogRenderer.setupFog and mod fog events, pack fogStart).
     */
    FOG_START(Type.FLOAT),
    /** float distance in blocks where fog is opaque (vanilla fog end, pack fogEnd). */
    FOG_END(Type.FLOAT),
    /** int fog shape: 0 = sphere, 1 = cylinder (vanilla fog shape, pack fogShape). */
    FOG_SHAPE(Type.INT),
    /**
     * Smoothed cave depth from zero in open sky to one underground. Packs receive it through the sky component of
     * eyeBrightness, eyeBrightnessSmooth, and lumenEyeBrightnessM. Pack only.
     */
    CAVE_FOG(Type.FLOAT),
    /**
     * Ground puddle wetness from zero to one. Without an override it follows rain in biomes where rain reaches the
     * camera, then dries with the pack's wetness timing. Packs and shader injections may use it independently of rain.
     */
    PUDDLE_WETNESS(Type.FLOAT);

    /** Value type; overrides must use the setter of the value's type. */
    public enum Type {
        /** Blended linearly by override weight. */
        FLOAT,
        /** Discrete: the winning override applies while its weight is above 0. */
        INT,
        /** Blended linearly per component by override weight. */
        VEC3,
        /** A texture ResourceLocation; discrete. */
        TEXTURE
    }

    private final Type type;

    LumenSceneValue(Type type) {
        this.type = type;
    }

    public Type type() {
        return this.type;
    }
}
