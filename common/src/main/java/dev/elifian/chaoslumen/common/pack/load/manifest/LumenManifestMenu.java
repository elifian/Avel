package dev.elifian.chaoslumen.common.pack.load.manifest;

import com.google.gson.JsonElement;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuColor;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuLayer;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuScreen;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyle;
import dev.elifian.chaoslumen.common.pack.load.include.LumenStageSourceReader;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class LumenManifestMenu {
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

    private final LumenManifestObject root;
    private final LumenStageSourceReader stageReader;
    private final LumenPackSource source;
    private final Set<String> packFiles;

    LumenManifestMenu(LumenManifestObject root, LumenStageSourceReader stageReader, LumenPackSource source,
            Set<String> packFiles) {
        this.root = root;
        this.stageReader = stageReader;
        this.source = source;
        this.packFiles = packFiles;
    }

    LumenMenuStyle read() throws IOException {
        if (!this.root.has("menu")) {
            return null;
        }
        LumenManifestObject menu = this.root.object("menu");
        menu.rejectKeysOtherThan(MENU_KEYS);
        LumenMenuStyle style = LumenMenuStyle.create(STYLE_ID).on(LumenMenuScreen.OPTIONS);
        LumenManifestObject colors = menu.object("colors");
        for (String key : colors.keys()) {
            LumenMenuColor color = Arrays.stream(LumenMenuColor.values()).filter(known -> known.key().equals(key))
                    .findFirst().orElse(null);
            if (color == null) {
                colors.problem(key, "is not a menu colour; use one of " + String.join(", ",
                        Arrays.stream(LumenMenuColor.values()).map(LumenMenuColor::key).toList()));
                continue;
            }
            Integer argb = argb(colors, key, colors.string(key, null));
            if (argb != null) {
                style = style.color(color, argb);
            }
        }
        Set<String> pages = pageNames();
        for (LumenManifestObject definition : menu.objectList("layers")) {
            LumenMenuLayer layer = layer(definition, pages);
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

    private LumenMenuLayer layer(LumenManifestObject definition, Set<String> pages) throws IOException {
        definition.rejectKeysOtherThan(LAYER_KEYS);
        List<String> sources = SOURCE_KEYS.stream().filter(definition::has).toList();
        if (sources.size() != 1) {
            definition.problems().add(LumenManifestLoading.MANIFEST_FILE + ": " + definition.path()
                    + " needs exactly one of color, texture or shader");
            return null;
        }
        LumenMenuLayer layer = switch (sources.get(0)) {
            case "color" -> colorLayer(definition);
            case "texture" -> textureLayer(definition);
            default -> shaderLayer(definition);
        };
        if (layer == null) {
            return null;
        }
        LumenMenuLayer.Placement placement = choice(definition, "place", LumenMenuLayer.Placement.class);
        LumenMenuLayer.Blend blend = choice(definition, "blend", LumenMenuLayer.Blend.class);
        LumenMenuLayer.Fit fit = choice(definition, "fit", LumenMenuLayer.Fit.class);
        if (definition.has("fit") && layer.kind() != LumenMenuLayer.Kind.TEXTURE) {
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

    private static LumenMenuLayer colorLayer(LumenManifestObject definition) {
        if (definition.isString("color")) {
            Integer argb = argb(definition, "color", definition.string("color", null));
            return argb == null ? null : LumenMenuLayer.color(argb);
        }
        List<String> stops = definition.strings("color");
        if (stops.size() != 2) {
            definition.problem("color", "must be a colour or a list of two, top and bottom");
            return null;
        }
        Integer top = argb(definition, "color", stops.get(0));
        Integer bottom = argb(definition, "color", stops.get(1));
        return top == null || bottom == null ? null : LumenMenuLayer.gradient(top, bottom);
    }

    private LumenMenuLayer textureLayer(LumenManifestObject definition) throws IOException {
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
        return LumenMenuLayer.texture(path, png);
    }

    private LumenMenuLayer shaderLayer(LumenManifestObject definition) throws IOException {
        String shader = definition.string("shader", null);
        if (shader == null) {
            return null;
        }
        String path = SHADERS_FOLDER + shader + "." + LumenShaderStage.FRAGMENT.extension();
        if (!SHADER_NAME.matcher(shader).matches()) {
            definition.problem("shader", "is not a usable shader name; use letters, digits, _, - and /");
            return null;
        }
        if (!this.packFiles.contains(path)) {
            definition.problem("shader", "needs " + path);
            return null;
        }
        String fragment = this.stageReader.readCollectingConstants(path, LumenShaderStage.FRAGMENT, new HashMap<>());
        return LumenMenuLayer.shader(path, fragment);
    }

    private static <E extends Enum<E>> E choice(LumenManifestObject definition, String key, Class<E> type) {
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

    private static Float opacity(LumenManifestObject definition) {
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

    private static Integer argb(LumenManifestObject section, String key, String hex) {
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
