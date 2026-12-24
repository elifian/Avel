package dev.elifian.avel.common.shader.host;

import java.util.List;
import java.util.Map;

/** The prelude as shader tests import it: Distant Horizons absent, a few biomes and no mod uniforms. */
public final class AvelTestPrelude {
    public static final List<String> SKY_ELEMENTS = List.of("SKY", "SUN", "MOON", "STARS", "CLOUDS", "WEATHER");
    public static final Map<String, Integer> BIOMES = Map.of("BIOME_NETHER_WASTES", 0, "BIOME_CRIMSON_FOREST", 1, "BIOME_WARPED_FOREST", 2, "BIOME_SOUL_SAND_VALLEY", 3, "BIOME_BASALT_DELTAS", 4);

    /** Host uniforms of a program outside a pack: the frame block alone, drawn without an alpha test. */
    public static final AvelHostUniforms HOST_UNIFORMS = new AvelHostUniforms(List.of(AvelHostBlock.FRAME), false);

    private AvelTestPrelude() {
    }

    public static String text() {
        return AvelHostPrelude.generate(false, SKY_ELEMENTS, BIOMES, List.of());
    }
}
