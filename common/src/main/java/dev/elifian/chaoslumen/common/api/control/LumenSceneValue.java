package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;

/**
 * Scene inputs ChaosLumen owns on behalf of vanilla rendering and the active shader pack. An override set through
 * {@link LumenSceneControl} is applied at the source: vanilla's own getters (sky/cloud/fog colour, star brightness,
 * rain, the celestial angle used by {@code renderSky}, the sun/moon textures) return the overridden value, and the
 * pack's uniforms are computed from the same values, so vanilla draws, mods reading vanilla state and pack GLSL all
 * see one consistent scene. Values are applied with or without an active pack unless stated otherwise.
 *
 * <p>Which parts of the sky are drawn, and by whom, is not a scene value: see {@link LumenElementControl}.</p>
 */
public enum LumenSceneValue {
    /** {@code vec3} sky colour (vanilla {@code ClientLevel.getSkyColor}, pack {@code skyColor}). */
    SKY_COLOR(Type.VEC3),
    /** {@code vec3} fog and clear colour (vanilla fog colour, pack {@code fogColor}). */
    FOG_COLOR(Type.VEC3),
    /** {@code float} fog density multiplier applied to the pack's {@code fogDensity}; pack only. */
    FOG_DENSITY(Type.FLOAT),
    /** {@code vec3} normalised view-space direction towards the sun ({@code sunPosition}); pack only. */
    SUN_DIRECTION(Type.VEC3),
    /** {@code vec3} normalised view-space direction towards the moon ({@code moonPosition}); pack only. */
    MOON_DIRECTION(Type.VEC3),
    /**
     * {@code float} celestial angle 0..1 (vanilla {@code getTimeOfDay}: 0 = noon, 0.5 = midnight): rotates vanilla's
     * sun, moon and stars and drives the pack's {@code sunAngle}, {@code shadowAngle}, {@code sunPosition},
     * {@code moonPosition} and {@code shadowLightPosition}. Blending wraps around the shorter way.
     */
    CELESTIAL_ANGLE(Type.FLOAT),
    /** {@code vec3} tint multiplied into the sun sprite (vanilla and pack-drawn) and exposed as {@code lumenSunColor}. */
    SUN_COLOR(Type.VEC3),
    /** {@code vec3} tint multiplied into the moon sprite (vanilla and pack-drawn) and exposed as {@code lumenMoonColor}. */
    MOON_COLOR(Type.VEC3),
    /**
     * {@code float} strength 0..1 of the sun in the pack's sky (1 = unchanged, 0 = none), exposed as
     * {@code lumenSunGlow}; pack only. Below 1, sky programs ({@code gbuffers_skybasic}, {@code gbuffers_skytextured},
     * {@code gbuffers_clouds}) and full-screen passes ({@code prepare}, {@code deferred}, {@code composite},
     * {@code final}, …) read {@code sunAngle} and {@code sunPosition} with the sun sunk along its path towards its
     * mirror image below the nearer horizon, so the pack's sun glare, daylight sky, light shafts and lens flares fade
     * out as after sunset. Geometry programs, {@code shadowLightPosition} and the shadow map keep the real sun, so
     * terrain lighting and shadows stay unchanged in packs that light geometry in {@code gbuffers} programs; packs that
     * light terrain in deferred passes from {@code sunPosition} lose that sunlight as well.
     */
    SUN_GLOW(Type.FLOAT),
    /** Texture of the sun sprite (single image, vanilla {@code textures/environment/sun.png} layout). */
    SUN_TEXTURE(Type.TEXTURE),
    /** Texture of the moon sprite (4x2 phase atlas, vanilla {@code textures/environment/moon_phases.png} layout). */
    MOON_TEXTURE(Type.TEXTURE),
    /** {@code int} moon phase 0..7 (vanilla moon sprite, pack {@code moonPhase}). */
    MOON_PHASE(Type.INT),
    /** {@code float} star brightness 0..1 (vanilla {@code ClientLevel.getStarBrightness}). */
    STAR_BRIGHTNESS(Type.FLOAT),
    /** {@code float} cloud layer height in blocks (vanilla clouds, pack {@code cloudHeight}). */
    CLOUD_HEIGHT(Type.FLOAT),
    /** {@code vec3} cloud colour (vanilla {@code ClientLevel.getCloudColor}, reaches pack cloud programs as vertex colour). */
    CLOUD_COLOR(Type.VEC3),
    /** {@code float} rain strength 0..1 (client {@code Level.getRainLevel}, pack {@code rainStrength}). */
    RAIN_STRENGTH(Type.FLOAT),
    /** {@code float} thunder strength 0..1 (client {@code Level.getThunderLevel}, pack {@code thunderStrength}). */
    THUNDER_STRENGTH(Type.FLOAT),
    /** {@code float} wetness 0..1 ({@code wetness}); pack only. */
    WETNESS(Type.FLOAT),
    /** {@code int} world time in ticks ({@code worldTime}); pack only. */
    WORLD_TIME(Type.INT),
    /** {@code float} ambient light level ({@code ambientLight}); pack only. */
    AMBIENT_LIGHT(Type.FLOAT),
    /** {@code float} night vision 0..1 ({@code nightVision}); pack only. */
    NIGHT_VISION(Type.FLOAT),
    /** {@code float} blindness 0..1 ({@code blindness}); pack only. */
    BLINDNESS(Type.FLOAT),
    /**
     * {@code float} strength of mod-provided coloured block light in pack programs, exposed as {@code
     * lumenBlockLightTint}: 1 when not overridden, 0 switches the tint off. {@link LumenInjectionProvider}s that colour
     * block light scale their effect by it, so users and mods control every such mod in one place.
     */
    BLOCK_LIGHT_TINT(Type.FLOAT),
    /**
     * {@code float} exposure multiplier 0..2 of the final image (1 = unchanged), applied after the pack's final pass
     * and exposed as {@code lumenExposure}; pack only.
     */
    EXPOSURE(Type.FLOAT),
    /**
     * {@code float} distance in blocks where fog starts (vanilla {@code RenderSystem} fog start after
     * {@code FogRenderer.setupFog} and mod fog events, pack {@code fogStart}).
     */
    FOG_START(Type.FLOAT),
    /** {@code float} distance in blocks where fog is opaque (vanilla fog end, pack {@code fogEnd}). */
    FOG_END(Type.FLOAT),
    /** {@code int} fog shape: 0 = sphere, 1 = cylinder (vanilla fog shape, pack {@code fogShape}). */
    FOG_SHAPE(Type.INT),
    /**
     * {@code float} how far underground the camera counts as 0..1 (0 = open sky, 1 = deep cave). Packs fade in cave
     * fog and darken the sky from the camera's smoothed sky light, so the value reaches them through the sky component
     * of {@code eyeBrightness}/{@code eyeBrightnessSmooth} ({@code 240 * (1 - caveFog)}) and
     * {@code lumenEyeBrightnessM}; pack only.
     */
    CAVE_FOG(Type.FLOAT),
    /**
     * {@code float} puddle wetness 0..1 of the ground, exposed as {@code lumenPuddleWetness}; pack only. Without an
     * override it follows rain: puddles fill while it rains where rain reaches the camera's biome and dry slowly
     * afterwards (the pack's {@code wetness} smoothing). Packs and injections read it to draw puddles, mods such as
     * weather overhauls set it to flood or dry the world independently of rain.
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
        /** A texture {@code ResourceLocation}; discrete. */
        TEXTURE
    }

    private final Type type;

    LumenSceneValue(Type type) {
        this.type = type;
    }

    /** Value type, which selects the {@link LumenSceneControl} setter to use. */
    public Type type() {
        return this.type;
    }
}
