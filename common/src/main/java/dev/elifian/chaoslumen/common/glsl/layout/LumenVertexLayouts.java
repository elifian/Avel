package dev.elifian.chaoslumen.common.glsl.layout;

import dev.elifian.chaoslib.common.ChaosLib;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuLayout;
import dev.elifian.chaoslumen.common.compat.chaoslib.LumenChaosLib;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LumenVertexLayouts {
    public static final String ATTR_ENTITY = "lumen_Entity";
    public static final String ATTR_MID_TEX = "lumen_MidTexCoord";
    public static final String ATTR_TANGENT = "lumen_Tangent";
    public static final String ATTR_MID_BLOCK = "lumen_MidBlock";
    public static final String ATTR_NORMAL = "lumen_Normal";
    public static final List<String> EXTENDED_NAMES = List.of(ATTR_ENTITY, ATTR_MID_TEX, ATTR_TANGENT, ATTR_MID_BLOCK);
    public static final List<String> SODIUM_EXTENDED_NAMES =
            List.of(ATTR_ENTITY, ATTR_MID_TEX, ATTR_TANGENT, ATTR_NORMAL,
            ATTR_MID_BLOCK);
    public static final String UNIFORM_SODIUM_REGION_OFFSET = "lumen_sodium_regionOffset";
    public static final String UNIFORM_SODIUM_TEX_COORD_SHRINK = "lumen_sodium_texCoordShrink";
    private static final float SODIUM_06_TEXTURE_FUZZ_AMOUNT = 1.0f / 64.0f;
    private static final float SODIUM_TEXTURE_MAX_COORD = 32768.0f;
    private static final boolean SODIUM_TERRAIN = true;
    private static final boolean NOT_SODIUM_TERRAIN = false;
    public static final float SODIUM_06_TEX_COORD_SHRINK =
            (1.0f - SODIUM_06_TEXTURE_FUZZ_AMOUNT) / SODIUM_TEXTURE_MAX_COORD;

    private static final List<String> VANILLA_ELEMENT_NAMES =
            List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal");
    private static final List<String> SODIUM_08_MESHER_ATTRIBUTES = List.of("a_Position", "a_Color", "a_TexCoord",
            "a_LightAndData");
    private static final List<String> SODIUM_05_MESHER_ATTRIBUTES = List.of("a_PosId", "a_Color", "a_TexCoord",
            "a_LightCoord");
    private static final String UNBOUND_LOCATION = "";
    private static final int SODIUM_05_UNBOUND_LEADING_LOCATIONS = 1;
    private static final int EMBEDDIUM_03_UNBOUND_LEADING_LOCATIONS = 0;
    private static final int SODIUM_08_UNBOUND_LEADING_LOCATIONS = 0;

    private static final String VANILLA_LAYOUT_PREFIX = "vanilla:";
    private static final String FULLSCREEN_LAYOUT_NAME = "lumen:FULLSCREEN";
    private static final String SODIUM_08_LAYOUT_NAME = "sodium:0.8";
    private static final String SODIUM_05_LAYOUT_NAME = "sodium:0.5";
    private static final String EMBEDDIUM_03_LAYOUT_NAME = "embeddium:0.3";
    private static final String ATTRIBUTE_LOCATION_DEFINE_PREFIX = "LUMEN_LOCATION_";
    private static final String SUPPLIED_DEFINE_PREFIX = "LUMEN_SUPPLIED_";
    private static final Map<String, String> NO_DEFINES = Map.of();

    private static final String ATTRIBUTE_LOCATION_GLSL = "layout/attribute_location.glsl";
    private static final String VERTEX_STATE_GLSL = "layout/vertex_state.glsl";
    private static final String VANILLA_ATTRIBUTES_GLSL = "layout/vanilla_attributes.glsl";
    private static final String VANILLA_INIT_GLSL = "layout/vanilla_init.glsl";
    private static final String FULLSCREEN_INIT_GLSL = "layout/fullscreen_init.glsl";
    private static final String SODIUM_SHARED_GLSL = "layout/sodium_shared.glsl";
    private static final String SODIUM_08_ATTRIBUTES_GLSL = "layout/sodium_0.8_attributes.glsl";
    private static final String SODIUM_08_CONSTANTS_GLSL = "layout/sodium_0.8_constants.glsl";
    private static final String SODIUM_08_INIT_GLSL = "layout/sodium_0.8_init.glsl";
    private static final String SODIUM_05_ATTRIBUTES_GLSL = "layout/sodium_0.5_attributes.glsl";
    private static final String EMBEDDIUM_03_ATTRIBUTES_GLSL = "layout/embeddium_0.3_attributes.glsl";
    private static final String SODIUM_05_CONSTANTS_GLSL = "layout/sodium_0.5_constants.glsl";
    private static final String SODIUM_05_INIT_GLSL = "layout/sodium_0.5_init.glsl";

    private static final LumenVertexLayout BLOCK = vanillaLayout("BLOCK",
            List.of("Position", "Color", "UV0", "UV2", "Normal"));
    private static final LumenVertexLayout NEW_ENTITY = vanillaLayout("NEW_ENTITY",
            List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal"));
    private static final LumenVertexLayout PARTICLE =
            vanillaLayout("PARTICLE", List.of("Position", "UV0", "Color", "UV2"));
    private static final LumenVertexLayout POSITION_COLOR =
            vanillaLayout("POSITION_COLOR", List.of("Position", "Color"));
    private static final LumenVertexLayout POSITION_TEX = vanillaLayout("POSITION_TEX", List.of("Position", "UV0"));
    private static final LumenVertexLayout POSITION_TEX_COLOR = vanillaLayout("POSITION_TEX_COLOR",
            List.of("Position", "UV0", "Color"));
    private static final LumenVertexLayout POSITION_COLOR_TEX = vanillaLayout("POSITION_COLOR_TEX",
            List.of("Position", "Color", "UV0"));
    private static final LumenVertexLayout FULLSCREEN = new LumenVertexLayout(FULLSCREEN_LAYOUT_NAME, List.of(),
            composePrelude(NO_DEFINES, VERTEX_STATE_GLSL, FULLSCREEN_INIT_GLSL), NOT_SODIUM_TERRAIN);
    private static final LumenVertexLayout SODIUM_08 =
            sodiumLayout(SODIUM_08_LAYOUT_NAME, SODIUM_08_UNBOUND_LEADING_LOCATIONS,
            SODIUM_08_MESHER_ATTRIBUTES, composePrelude(NO_DEFINES, ATTRIBUTE_LOCATION_GLSL, SODIUM_08_ATTRIBUTES_GLSL,
                    SODIUM_08_CONSTANTS_GLSL, VERTEX_STATE_GLSL, SODIUM_SHARED_GLSL, SODIUM_08_INIT_GLSL));
    private static final LumenVertexLayout SODIUM_05 =
            sodiumLayout(SODIUM_05_LAYOUT_NAME, SODIUM_05_UNBOUND_LEADING_LOCATIONS,
            SODIUM_05_MESHER_ATTRIBUTES, sodium05FormatPrelude(SODIUM_05_ATTRIBUTES_GLSL));
    private static final LumenVertexLayout EMBEDDIUM_03 = sodiumLayout(EMBEDDIUM_03_LAYOUT_NAME,
            EMBEDDIUM_03_UNBOUND_LEADING_LOCATIONS, SODIUM_05_MESHER_ATTRIBUTES,
            sodium05FormatPrelude(EMBEDDIUM_03_ATTRIBUTES_GLSL));
    private static final LumenVertexLayout CHAOS_ENGINE = LumenChaosLib.isPresent() ? chaosEngineLayout() : null;
    private static final List<LumenVertexLayout> BUILT_IN = builtIn();
    private static final Map<String, LumenVertexLayout> DYNAMIC_VANILLA_LAYOUTS = new ConcurrentHashMap<>();
    private static final Map<String, LumenVertexLayout> ADDON_LAYOUTS = new ConcurrentHashMap<>();
    private static final String ADDON_INIT_DEFAULTS_GLSL = "layout/addon_init_defaults.glsl";
    private static final String CHAOS_ENGINE_LAYOUT_NAME = "chaoslib:engine";
    private static final String CHAOS_ENGINE_GLSL = "shaders/internal/shaderpack_inject/engine.glsl";
    private static final String CHAOS_ENGINE_INIT_GLSL = "layout/chaoslib_engine_init.glsl";

    private LumenVertexLayouts() {
    }

    public static LumenVertexLayout vanillaBlock() {
        return BLOCK;
    }

    public static LumenVertexLayout vanillaEntity() {
        return NEW_ENTITY;
    }

    public static LumenVertexLayout vanillaPositionTex() {
        return POSITION_TEX;
    }

    public static LumenVertexLayout vanillaPositionTexColor() {
        return POSITION_TEX_COLOR;
    }

    public static LumenVertexLayout fullscreen() {
        return FULLSCREEN;
    }

    public static LumenVertexLayout sodium08() {
        return SODIUM_08;
    }

    public static LumenVertexLayout sodium05() {
        return SODIUM_05;
    }

    public static LumenVertexLayout embeddium03() {
        return EMBEDDIUM_03;
    }

    public static LumenVertexLayout chaosEngine() {
        return CHAOS_ENGINE;
    }

    public static List<LumenVertexLayout> all() {
        return BUILT_IN;
    }

    public static LumenVertexLayout byName(String name) {
        for (LumenVertexLayout layout : all()) {
            if (layout.name().equals(name)) {
                return layout;
            }
        }
        LumenVertexLayout addon = ADDON_LAYOUTS.get(name);
        return addon != null ? addon : DYNAMIC_VANILLA_LAYOUTS.get(name);
    }

    public static LumenVertexLayout registerAddon(String name, List<String> attributes, String declarations,
            String init) {
        List<String> attributeNames = new ArrayList<>(attributes.size());
        StringBuilder prelude = new StringBuilder(LumenShaderResources.load(ATTRIBUTE_LOCATION_GLSL));
        for (int location = 0; location < attributes.size(); location++) {
            String attribute = attributes.get(location).trim();
            attributeNames.add(attribute.substring(attribute.lastIndexOf(' ') + 1));
            prelude.append("LUMEN_ATTRIBUTE_LOCATION(").append(location).append(") in ").append(attribute)
                    .append(";\n");
        }
        prelude.append(declarations).append('\n')
                .append(LumenShaderResources.load(VERTEX_STATE_GLSL))
                .append(LumenShaderResources.load(ADDON_INIT_DEFAULTS_GLSL)).append(init).append("\n}\n");
        LumenVertexLayout layout = new LumenVertexLayout(name, List.copyOf(attributeNames), prelude.toString(),
                NOT_SODIUM_TERRAIN);
        ADDON_LAYOUTS.put(name, layout);
        return layout;
    }

    public static boolean isAddon(LumenVertexLayout layout) {
        return layout != null && ADDON_LAYOUTS.get(layout.name()) == layout;
    }

    public static LumenVertexLayout vanilla(String formatName, List<String> elementNames) {
        LumenVertexLayout known = byName(VANILLA_LAYOUT_PREFIX + formatName);
        if (known != null && vanillaElementNames(known).equals(elementNames)) {
            return known;
        }
        LumenVertexLayout layout = vanillaLayout(formatName, elementNames);
        DYNAMIC_VANILLA_LAYOUTS.put(layout.name(), layout);
        return layout;
    }

    private static LumenVertexLayout vanillaLayout(String formatName, List<String> elementNames) {
        List<String> attributes = new ArrayList<>(elementNames);
        attributes.addAll(EXTENDED_NAMES);
        Map<String, String> defines = vanillaAttributeLocationDefines(attributes);
        for (String extended : EXTENDED_NAMES) {
            if (elementNames.contains(extended)) {
                defines.put(SUPPLIED_DEFINE_PREFIX + extended, "1");
            }
        }
        String prelude = composePrelude(defines, ATTRIBUTE_LOCATION_GLSL,
                VANILLA_ATTRIBUTES_GLSL, VERTEX_STATE_GLSL, VANILLA_INIT_GLSL);
        return new LumenVertexLayout(VANILLA_LAYOUT_PREFIX + formatName, List.copyOf(attributes), prelude,
                NOT_SODIUM_TERRAIN);
    }

    private static Map<String, String> vanillaAttributeLocationDefines(List<String> attributes) {
        Map<String, String> locationDefines = new LinkedHashMap<>();
        for (int location = 0; location < attributes.size(); location++) {
            String attribute = attributes.get(location);
            if (isDeclaredByVanillaPrelude(attribute)) {
                locationDefines.putIfAbsent(ATTRIBUTE_LOCATION_DEFINE_PREFIX + attribute, Integer.toString(location));
            }
        }
        return locationDefines;
    }

    private static boolean isDeclaredByVanillaPrelude(String attribute) {
        return VANILLA_ELEMENT_NAMES.contains(attribute) || EXTENDED_NAMES.contains(attribute);
    }

    private static List<String> vanillaElementNames(LumenVertexLayout layout) {
        List<String> attributes = layout.attributes();
        return attributes.subList(0, attributes.size() - EXTENDED_NAMES.size());
    }

    private static String sodium05FormatPrelude(String attributesResource) {
        return composePrelude(NO_DEFINES, ATTRIBUTE_LOCATION_GLSL, attributesResource, SODIUM_05_CONSTANTS_GLSL,
                VERTEX_STATE_GLSL, SODIUM_SHARED_GLSL, SODIUM_05_INIT_GLSL);
    }

    private static LumenVertexLayout sodiumLayout(String name, int unboundLeadingLocations,
            List<String> mesherAttributes,
            String prelude) {
        List<String> attributes = new ArrayList<>(Collections.nCopies(unboundLeadingLocations, UNBOUND_LOCATION));
        attributes.addAll(mesherAttributes);
        attributes.addAll(SODIUM_EXTENDED_NAMES);
        return new LumenVertexLayout(name, List.copyOf(attributes), prelude, SODIUM_TERRAIN);
    }

    private static List<LumenVertexLayout> builtIn() {
        List<LumenVertexLayout> layouts = new ArrayList<>(List.of(BLOCK, NEW_ENTITY, PARTICLE, POSITION_COLOR,
                POSITION_TEX, POSITION_TEX_COLOR, POSITION_COLOR_TEX, FULLSCREEN, SODIUM_08, SODIUM_05, EMBEDDIUM_03));
        if (CHAOS_ENGINE != null) {
            layouts.add(CHAOS_ENGINE);
        }
        return List.copyOf(layouts);
    }

    private static LumenVertexLayout chaosEngineLayout() {
        Map<Integer, String> located = Map.of(
                ChaosGpuLayout.ATTRIBUTE_PACK_POSITION, "Position",
                ChaosGpuLayout.ATTRIBUTE_PACK_COLOR, "Color",
                ChaosGpuLayout.ATTRIBUTE_PACK_UV0, "UV0",
                ChaosGpuLayout.ATTRIBUTE_PACK_OVERLAY, "UV1",
                ChaosGpuLayout.ATTRIBUTE_PACK_LIGHTMAP, "UV2",
                ChaosGpuLayout.ATTRIBUTE_PACK_NORMAL, "Normal",
                ChaosGpuLayout.ATTRIBUTE_PACK_ENTITY_ID, ATTR_ENTITY,
                ChaosGpuLayout.ATTRIBUTE_PACK_MID_TEX_COORD, ATTR_MID_TEX,
                ChaosGpuLayout.ATTRIBUTE_PACK_TANGENT, ATTR_TANGENT,
                ChaosGpuLayout.ATTRIBUTE_PACK_TANGENT + 1, ATTR_MID_BLOCK);
        List<String> attributes = new ArrayList<>();
        Map<String, String> defines = new LinkedHashMap<>();
        for (int location = 0; location <= ChaosGpuLayout.ATTRIBUTE_PACK_TANGENT + 1; location++) {
            String attribute = located.getOrDefault(location, UNBOUND_LOCATION);
            attributes.add(attribute);
            if (!attribute.equals(UNBOUND_LOCATION)) {
                defines.put(ATTRIBUTE_LOCATION_DEFINE_PREFIX + attribute, Integer.toString(location));
            }
        }
        String prelude = composePrelude(defines, ATTRIBUTE_LOCATION_GLSL, VANILLA_ATTRIBUTES_GLSL, VERTEX_STATE_GLSL)
                + LumenShaderResources.load(ChaosLib.id(CHAOS_ENGINE_GLSL))
                + LumenShaderResources.load(CHAOS_ENGINE_INIT_GLSL);
        return new LumenVertexLayout(CHAOS_ENGINE_LAYOUT_NAME, List.copyOf(attributes), prelude, NOT_SODIUM_TERRAIN);
    }

    private static String composePrelude(Map<String, String> defines, String... resourceNames) {
        StringBuilder prelude = new StringBuilder();
        for (String resourceName : resourceNames) {
            prelude.append(LumenShaderResources.load(resourceName));
        }
        return LumenShaderResources.withDefines(prelude.toString(), defines);
    }
}
