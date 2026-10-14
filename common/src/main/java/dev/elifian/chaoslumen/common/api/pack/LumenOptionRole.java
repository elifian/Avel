package dev.elifian.chaoslumen.common.api.pack;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Locale;

/**
 * Common settings a mod can find in any pack without knowing its option names. A native pack names its options in
 * the roles section of lumen.json5; other packs are matched by the OptiFine standard names where one exists
 * (shadowMapResolution, shadowDistance, sunPathRotation, ambientOcclusionLevel) or by a role.<key> entry in
 * shaders.properties.
 */
@ChaosApi.Since("0.1.0")
public enum LumenOptionRole {
    /** Toggle that turns shadows on and off. */
    SHADOWS(null),
    /** Shadow map size in pixels. */
    SHADOW_RESOLUTION("shadowMapResolution"),
    /** How far shadows reach, in blocks. */
    SHADOW_DISTANCE("shadowDistance"),
    /** Tilt of the sun's path in degrees. */
    SUN_PATH_ROTATION("sunPathRotation"),
    /** Strength of ambient occlusion. */
    AMBIENT_OCCLUSION("ambientOcclusionLevel"),
    VOLUMETRIC_LIGHT(null),
    BLOOM(null),
    DEPTH_OF_FIELD(null),
    MOTION_BLUR(null),
    REFLECTIONS(null),
    CLOUDS(null),
    ANTI_ALIASING(null);

    private final String standardOption;

    LumenOptionRole(String standardOption) {
        this.standardOption = standardOption;
    }

    /** Name used in lumen.json5 roles and role.<key> properties, e.g. shadow_resolution. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** OptiFine standard option name for this setting, null when there is none. */
    public String standardOption() {
        return this.standardOption;
    }
}
