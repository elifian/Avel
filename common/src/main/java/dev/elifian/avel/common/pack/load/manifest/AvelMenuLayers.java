package dev.elifian.avel.common.pack.load.manifest;

import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.emit.AvelShaderSourceMap;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Layer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerFill;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelOptionMode;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderNames;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the menu layers of a checked AvelSL pack into {@link AvelMenuLayer}s. A code layer becomes a GLSL 410 fragment
 * shader in the form the menu painter draws: {@code texcoord} in, the menu uniforms, one {@code menuOption_<NAME>}
 * float per option the layer reads and one {@code menuHover_<NAME>} per hover it reads. Layers read options live.
 */
public final class AvelMenuLayers {
    public static final String OPTION_PREFIX = "menuOption_";
    public static final String HOVER_PREFIX = "menuHover_";
    private static final AvelShaderTarget TARGET = AvelShaderTarget.GLSL_410;
    private static final String BUILTIN_PREFIX = AvelShaderNames.GENERATED_PREFIX;
    private static final String SCREEN_COLOR = BUILTIN_PREFIX + "screen_color";
    private static final String SCREEN_UV = BUILTIN_PREFIX + "screen_uv";
    private static final String ENTRY = BUILTIN_PREFIX + "layer";
    private static final Map<String, String> MENU_UNIFORMS = Map.of(BUILTIN_PREFIX + "menu_time", "menuTime", BUILTIN_PREFIX + "menu_resolution", "menuResolution", BUILTIN_PREFIX + "menu_mouse", "menuMouse", BUILTIN_PREFIX + "menu_accent", "menuAccent");
    private static final String HOVER_GENERATED = BUILTIN_PREFIX + "hover_";
    private static volatile Map<String, AvelShaderSourceMap> sourceMaps = Map.of();

    /** Reads a PNG of the pack by path relative to the pack source root. */
    public interface Pictures {
        byte[] read(String path) throws IOException;
    }

    private AvelMenuLayers() {
    }

    /**
     * Returns the layers of {@code result} in pack order.
     *
     * @throws IOException if a picture cannot be read
     * @throws IllegalArgumentException if a code layer reads something a menu layer cannot have, or needs a feature GLSL 410 lacks
     */
    public static List<AvelMenuLayer> layers(AvelShaderSession.Result result, Pictures pictures) throws IOException {
        List<AvelMenuLayer> layers = new ArrayList<>(result.layers().size());
        Map<String, AvelShaderSourceMap> maps = new HashMap<>();
        for (AvelShaderSession.PlacedLayer placed : result.layers()) {
            Layer layer = placed.layer();
            AvelMenuLayer built;
            if (layer.fill() instanceof LayerFill.Gradient gradient) {
                built = AvelMenuLayer.gradient(gradient.top(), gradient.bottom());
            } else if (layer.fill() instanceof LayerFill.Picture picture) {
                built = AvelMenuLayer.texture(picture.path(), pictures.read(picture.path())).fitting(AvelMenuLayer.Fit.valueOf(picture.fit().name()));
            } else {
                AvelEmittedShader emitted = emit(result, layer);
                maps.put(emitted.text(), emitted.sourceMap());
                built = AvelMenuLayer.shader(layer.name(), emitted.text());
            }
            layers.add(built
                    .placed(AvelMenuLayer.Placement.valueOf(layer.place().name()))
                    .blending(AvelMenuLayer.Blend.valueOf(layer.blend().name()))
                    .withOpacity(layer.opacity())
                    .onPages(layer.pages().toArray(String[]::new)));
        }
        sourceMaps = maps;
        return layers;
    }

    /** Returns a driver compile log of {@code shaderSource} with the AvelSL line appended to each line that names one. */
    public static String annotate(String log, String shaderSource) {
        AvelShaderSourceMap map = sourceMaps.get(shaderSource);
        return map == null ? log : map.annotate(log);
    }

    private static AvelEmittedShader emit(AvelShaderSession.Result result, Layer layer) {
        List<AvelLinkedShader> linked = AvelShaderLinker.link(List.copyOf(result.modules().values()), layer.entries(), AvelShaderSpecialization.DEFAULTS);
        AvelLinkedShader shader = linked.get(0);
        AvelShaderReflection reflection = AvelShaderReflector.reflect(linked, TARGET).get(0);
        if (!reflection.resources().isEmpty()) throw new IllegalArgumentException("Menu layer " + layer.name() + " reads " + reflection.resources().get(0).id() + "; a layer reads options and menu built-ins only");
        AvelEmittedShader body = AvelShaderEmitter.emitEmbedded(shader, reflection, ENTRY, AvelMenuLayers::generatedName);
        Map<String, Option> options = new HashMap<>();
        for (AvelLinkedShader.LinkedOption linkedOption : shader.options()) {
            if (linkedOption.mode() == AvelOptionMode.LIVE) options.put(linkedOption.option().id().toString(), linkedOption.option());
        }
        StringBuilder text = new StringBuilder(body.text().length() + 512);
        text.append(TARGET.versionLine()).append('\n');
        text.append("layout(location = 0) in vec2 texcoord;\n");
        text.append("layout(location = 0) out vec4 ").append(SCREEN_COLOR).append(";\n");
        Map<String, String> assignments = new LinkedHashMap<>();
        for (AvelShaderReflection.Uniform uniform : reflection.uniforms()) {
            String name = generatedName(uniform.name());
            if (uniform.source().startsWith("menu.") || uniform.source().startsWith("hover.")) {
                text.append("uniform ").append(uniform.type()).append(' ').append(name).append(";\n");
                continue;
            }
            Option option = options.get(uniform.source());
            if (option == null) throw new IllegalArgumentException("Menu layer " + layer.name() + " reads uniform " + uniform.source() + "; a layer reads options and menu built-ins only");
            String live = OPTION_PREFIX + option.id().name();
            text.append("uniform float ").append(live).append(";\n");
            text.append(uniform.type()).append(' ').append(uniform.name()).append(";\n");
            assignments.put(uniform.name(), fromFloat(option.type(), live, layer.name(), option.id().name()));
        }
        int headerLines = lines(text);
        text.append(body.text());
        text.append("void main() {\n");
        assignments.forEach((name, value) -> text.append("    ").append(name).append(" = ").append(value).append(";\n"));
        text.append("    ").append(ENTRY).append("();\n}\n");
        List<AvelShaderLocation> lines = new ArrayList<>(headerLines + body.sourceMap().lines().size());
        for (int i = 0; i < headerLines; i++) lines.add(null);
        lines.addAll(body.sourceMap().lines());
        return new AvelEmittedShader(text.toString(), new AvelShaderSourceMap(lines), reflection);
    }

    private static String generatedName(String name) {
        String menu = MENU_UNIFORMS.get(name);
        if (menu != null) return menu;
        if (name.startsWith(HOVER_GENERATED)) return HOVER_PREFIX + name.substring(HOVER_GENERATED.length());
        return name.equals(SCREEN_UV) ? "texcoord" : name;
    }

    /* The menu hands every option over as a number: booleans as 0 or 1, choices as their value. */
    private static String fromFloat(AvelShaderType type, String uniform, String layer, String option) {
        if (type.equals(AvelShaderType.FLOAT)) return uniform;
        if (type.equals(AvelShaderType.BOOL)) return uniform + " != 0.0";
        if (type.equals(AvelShaderType.INT)) return "int(round(" + uniform + "))";
        if (type.equals(AvelShaderType.UINT)) return "uint(round(" + uniform + "))";
        throw new IllegalArgumentException("Menu layer " + layer + " reads option " + option + " of type " + type + "; a layer reads bool, int, uint and float options");
    }

    private static int lines(StringBuilder text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') count++;
        }
        return count;
    }
}
