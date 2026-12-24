package dev.elifian.avel.common.shader.host;

import java.util.List;

/** The host render stages in their numbered order; a stage's number is its index, shared by the GLSL macros, AvelSL constants and the draw uniform. */
public final class AvelRenderStages {
    public static final List<String> NAMES = List.of("NONE", "SKY", "SUNSET", "CUSTOM_SKY", "SUN", "MOON", "STARS", "VOID", "TERRAIN_SOLID", "TERRAIN_CUTOUT_MIPPED", "TERRAIN_CUTOUT", "ENTITIES", "BLOCK_ENTITIES", "DESTROY", "OUTLINE", "DEBUG", "HAND_SOLID", "TERRAIN_TRANSLUCENT", "TRIPWIRE", "PARTICLES", "CLOUDS", "RAIN_SNOW", "WORLD_BORDER", "HAND_TRANSLUCENT");

    /** Depth the hand is flattened to, as the MC_HAND_DEPTH constant spells it. */
    public static final String HAND_DEPTH = "0.125";

    private AvelRenderStages() {
    }
}
