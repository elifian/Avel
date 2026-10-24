package dev.elifian.avel.common.pack.program;

import java.util.LinkedHashMap;
import java.util.Map;

public final class AvelDistantHorizonsPrograms {
    public static final String TERRAIN = "dh_terrain";
    public static final String WATER = "dh_water";
    public static final String SHADOW = "dh_shadow";
    public static final String SHADOW_FLAG = "dhShadow.enabled";
    public static final String MACRO = "DISTANT_HORIZONS";
    public static final Map<String, String> PASS_TYPES = Map.of("gbuffers/dh_terrain", TERRAIN, "gbuffers/dh_water", WATER, "shadow/dh", SHADOW);
    public static final Map<String, String> MACROS = macros("UNKNOWN", "LEAVES", "STONE", "WOOD", "METAL", "DIRT", "LAVA", "DEEPSLATE", "SNOW", "SAND", "TERRACOTTA", "NETHER_STONE", "WATER", "GRASS", "AIR", "ILLUMINATED");

    private AvelDistantHorizonsPrograms() {
    }

    private static Map<String, String> macros(String... materials) {
        Map<String, String> macros = new LinkedHashMap<>();
        macros.put(MACRO, "");
        for (int id = 0; id < materials.length; id++) macros.put("DH_BLOCK_" + materials[id], Integer.toString(id));
        return Map.copyOf(macros);
    }
}
