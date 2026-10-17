package dev.elifian.avel.common.pack.load.manifest;

import com.google.gson.JsonElement;
import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class AvelManifestMenu {
    private static final String STYLE_ID = "pack";
    private static final String MAIN_PAGE = "main";
    private static final String SHADERS_FOLDER = "shaders/";
    private static final Set<String> MENU_KEYS = Set.of("colors", "layers");
    private static final Set<String> LAYER_KEYS = Set.of("color", "texture", "shader", "place", "blend", "opacity",
            "fit", "pages");
    private static final List<String> SOURCE_KEYS = List.of("color", "texture", "shader");
    private static final Pattern HEX_COLOR = Pattern.compile("#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");
    private static final Pattern SHADER_NAME = Pattern.compile("[A-Za-z0-9_/-]+");
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G'};
    private static final int RGB_DIGITS = 6;
    private static final int OPAQUE_ALPHA = 0xFF000000;
    private static final int HEX = 16;

    private final AvelManifestObject root;
    private final AvelStageSourceReader stageReader;
    private final AvelPackSource source;
    private final Set<String> packFiles;

    AvelManifestMenu(AvelManifestObject root, AvelStageSourceReader stageReader, AvelPackSource source,
            Set<String> packFiles) {
        this.root = root;
        this.stageReader = stageReader;
        this.source = source;
        this.packFiles = packFiles;
    }

    AvelMenuStyle read() throws IOException {
        if (!this.root.has("menu")) {
            return null;
        }
        AvelManifestObject menu = this.root.object("menu");
        menu.rejectKeysOtherThan(MENU_KEYS);
        AvelMenuStyle style = AvelMenuStyle.create(STYLE_ID).on(AvelMenuScreen.OPTIONS);
        AvelManifestObject colors = menu.object("colors");
        for (String key : colors.keys()) {
            AvelMenuColor color = Arrays.stream(AvelMenuColor.values()).filter(known -> known.key().equals(key))
                    .findFirst().orElse(null);
            if (color == null) {
                colors.problem(key, "is not a menu colour; use one of " + String.join(", ",
                        Arrays.stream(AvelMenuColor.values()).map(AvelMenuColor::key).toList()));
                continue;
            }
            Integer argb = argb(colors, key, colors.string(key, null));
            if (argb != null) {
                style = style.color(color, argb);
            }
        }
        Set<String> pages = pageNames();
        for (AvelManifestObject definition : menu.objectList("layers")) {
            AvelMenuLayer layer = layer(definition, pages);
            if (layer != null) {
                style = style.layer(layer);
            }
        }
        return style;
    }

    private Set<String> pageNames() {
        Set<String> pages = new LinkedHashSet<>();
        pages.add(MAIN_PAGE);
        JsonElement screens = this.root.get("screens");
        if (screens != null && screens.isJsonObject()) {
            pages.addAll(screens.getAsJsonObject().keySet());
        }
        return pages;
    }

    private AvelMenuLayer layer(AvelManifestObject definition, Set<String> pages) throws IOException {
        definition.rejectKeysOtherThan(LAYER_KEYS);
        List<String> sources = SOURCE_KEYS.stream().filter(definition::has).toList();
        if (sources.size() != 1) {
            definition.problems().add(AvelManifestLoading.MANIFEST_FILE + ": " + definition.path()
                    + " needs exactly one of color, texture or shader");
            return null;
        }
        AvelMenuLayer layer = switch (sources.get(0)) {
            case "color" -> colorLayer(definition);
            case "texture" -> textureLayer(definition);
            default -> shaderLayer(definition);
        };
        if (layer == null) {
            return null;
        }
        AvelMenuLayer.Placement placement = choice(definition, "place", AvelMenuLayer.Placement.class);
        AvelMenuLayer.Blend blend = choice(definition, "blend", AvelMenuLayer.Blend.class);
        AvelMenuLayer.Fit fit = choice(definition, "fit", AvelMenuLayer.Fit.class);
        if (definition.has("fit") && layer.kind() != AvelMenuLayer.Kind.TEXTURE) {
            definition.problem("fit", "only applies to texture layers");
        }
        Float opacity = opacity(definition);
        List<String> layerPages = definition.strings("pages");
        for (String page : layerPages) {
            if (!pages.contains(page)) {
                definition.problem("pages", "names " + page + ", which is not a screen; use main or a key of screens");
            }
        }
        if (placement == null || blend == null || fit == null || opacity == null) {
            return null;
        }
        return layer.placed(placement).blending(blend).fitting(fit).withOpacity(opacity)
                .onPages(layerPages.toArray(String[]::new));
    }

    private static AvelMenuLayer colorLayer(AvelManifestObject definition) {
        if (definition.isString("color")) {
            Integer argb = argb(definition, "color", definition.string("color", null));
            return argb == null ? null : AvelMenuLayer.color(argb);
        }
        List<String> stops = definition.strings("color");
        if (stops.size() != 2) {
            definition.problem("color", "must be a colour or a list of two, top and bottom");
            return null;
        }
        Integer top = argb(definition, "color", stops.get(0));
        Integer bottom = argb(definition, "color", stops.get(1));
        return top == null || bottom == null ? null : AvelMenuLayer.gradient(top, bottom);
    }

    private AvelMenuLayer textureLayer(AvelManifestObject definition) throws IOException {
        String file = definition.string("texture", null);
        if (file == null) {
            return null;
        }
        String path = SHADERS_FOLDER + (file.startsWith("/") ? file.substring(1) : file);
        if (!this.packFiles.contains(path)) {
            definition.problem("texture", file + " is not in the pack's shaders folder");
            return null;
        }
        byte[] png = this.source.readBytes(path);
        if (png == null || !isPng(png)) {
            definition.problem("texture", file + " is not a PNG image");
            return null;
        }
        return AvelMenuLayer.texture(path, png);
    }

    private AvelMenuLayer shaderLayer(AvelManifestObject definition) throws IOException {
        String shader = definition.string("shader", null);
        if (shader == null) {
            return null;
        }
        String path = SHADERS_FOLDER + shader + "." + AvelShaderStage.FRAGMENT.extension();
        if (!SHADER_NAME.matcher(shader).matches()) {
            definition.problem("shader", "is not a usable shader name; use letters, digits, _, - and /");
            return null;
        }
        if (!this.packFiles.contains(path)) {
            definition.problem("shader", "needs " + path);
            return null;
        }
        String fragment = this.stageReader.readCollectingConstants(path, AvelShaderStage.FRAGMENT, new HashMap<>());
        return AvelMenuLayer.shader(path, fragment);
    }

    private static <E extends Enum<E>> E choice(AvelManifestObject definition, String key, Class<E> type) {
        E[] values = type.getEnumConstants();
        String name = definition.string(key, values[0].name().toLowerCase(Locale.ROOT));
        if (name == null) {
            return null;
        }
        for (E value : values) {
            if (value.name().toLowerCase(Locale.ROOT).equals(name)) {
                return value;
            }
        }
        definition.problem(key, "must be one of " + String.join(", ",
                Arrays.stream(values).map(value -> value.name().toLowerCase(Locale.ROOT)).toList()));
        return null;
    }

    private static Float opacity(AvelManifestObject definition) {
        String literal = definition.literal("opacity", "1");
        float opacity = number(literal);
        if (opacity >= 0.0f && opacity <= 1.0f) {
            return opacity;
        }
        definition.problem("opacity", "must be a number from 0 to 1, got " + literal);
        return null;
    }

    private static float number(String literal) {
        try {
            return Float.parseFloat(literal);
        } catch (NumberFormatException notANumber) {
            return Float.NaN;
        }
    }

    private static Integer argb(AvelManifestObject section, String key, String hex) {
        if (hex == null) {
            return null;
        }
        if (!HEX_COLOR.matcher(hex).matches()) {
            section.problem(key, "must be #RRGGBB or #AARRGGBB, got " + hex);
            return null;
        }
        int value = (int) Long.parseLong(hex.substring(1), HEX);
        return hex.length() - 1 == RGB_DIGITS ? OPAQUE_ALPHA | value : value;
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= PNG_SIGNATURE.length
                && Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE);
    }
}
