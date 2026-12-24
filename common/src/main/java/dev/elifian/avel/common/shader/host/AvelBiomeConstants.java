package dev.elifian.avel.common.shader.host;

import java.util.List;

/** The biome constants that never change at run time; a biome's own constant depends on the loaded registry and is passed to the prelude. */
public final class AvelBiomeConstants {
    /** Precipitation kinds in the order of their numbers, as {@code PPT_<name>}. */
    public static final List<String> PRECIPITATIONS = List.of("NONE", "RAIN", "SNOW");

    private AvelBiomeConstants() {
    }
}
