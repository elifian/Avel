package dev.elifian.avel.common.runtime.edit;

import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditCodec;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.convert.AvelPackConverter;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.runtime.AvelGraphRuntime;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the player's edits into a native AvelSL pack so it loads the same without them: a parameter becomes the default
 * of its option, a disabled pass gets {@code when(false)}, a pass tweak rewrites its {@code blend} and {@code scale}.
 * Every edit the source can't express goes to {@link #EDITS_FILE} under {@link #PACK_OWNER}, which the loader applies.
 */
public final class AvelPipelineExport {
    /** Pack file of the edits the source can't express, in {@link AvelGraphEditCodec} form. */
    public static final String EDITS_FILE = "edits.json";
    /** Owner of the edits a pack brings in {@link #EDITS_FILE}. */
    public static final String PACK_OWNER = "pack";
    private static final String MODULE_SUFFIX = ".avsl";
    private static final String EXPORT_SUFFIX = " edited";
    private static final double VALUE_TOLERANCE = 1.0e-6;

    public record Exported(Map<String, byte[]> files, List<AvelGraphEdit> written, List<AvelGraphEdit> carried) {
    }

    public record Saved(Path folder, List<AvelGraphEdit> written, List<AvelGraphEdit> carried) {
    }

    private AvelPipelineExport() {
    }

    /**
     * Exports the pack read from source with edits into a new folder {@code "<pack> edited"} in shaderpacks; an Iris pack
     * is converted to AvelSL first.
     *
     * @throws AvelPackException when an Iris pack can't be converted
     */
    public static Saved export(AvelPackSource source, boolean isNative, Path shaderpacks, List<AvelGraphEdit> edits) throws IOException, AvelPackException {
        Map<String, byte[]> files = isNative ? read(source) : AvelPackConverter.convert(source, AvelGraphRuntime.biomeConstants(), (step, done, total) -> {
        }).files();
        Exported exported = apply(files, edits);
        Path folder = outputFolder(shaderpacks, source.name());
        for (Map.Entry<String, byte[]> file : exported.files().entrySet()) {
            Path target = folder.resolve(file.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
        }
        return new Saved(folder, exported.written(), exported.carried());
    }

    /** files of an AvelSL pack with edits written in; files it doesn't change are shared, not copied. */
    public static Exported apply(Map<String, byte[]> files, List<AvelGraphEdit> edits) {
        Map<String, String> modules = new LinkedHashMap<>();
        files.forEach((path, bytes) -> {
            if (path.endsWith(MODULE_SUFFIX)) modules.put(path, new String(bytes, StandardCharsets.UTF_8));
        });
        List<AvelGraphEdit> written = new ArrayList<>();
        List<AvelGraphEdit> carried = new ArrayList<>();
        for (AvelGraphEdit edit : edits) {
            if (write(modules, edit.operation())) written.add(edit);
            else carried.add(new AvelGraphEdit(PACK_OWNER, edit.priority(), edit.operation()));
        }
        Map<String, byte[]> exported = new LinkedHashMap<>(files);
        modules.forEach((path, text) -> exported.put(path, text.getBytes(StandardCharsets.UTF_8)));
        if (carried.isEmpty()) exported.remove(EDITS_FILE);
        else exported.put(EDITS_FILE, AvelGraphEditCodec.encode(carried).toString().getBytes(StandardCharsets.UTF_8));
        return new Exported(exported, written, carried);
    }

    private static Map<String, byte[]> read(AvelPackSource source) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (String path : source.list("")) files.put(path, source.readBytes(path));
        return files;
    }

    private static Path outputFolder(Path shaderpacks, String pack) {
        String name = pack.replaceFirst("(?i)\\.zip$", "") + EXPORT_SUFFIX;
        Path output = shaderpacks.resolve(name);
        for (int copy = 2; Files.exists(output); copy++) output = shaderpacks.resolve(name + " " + copy);
        return output;
    }

    /** Writes operation into the module that declares what it changes; false when the source can't express it. */
    private static boolean write(Map<String, String> modules, AvelGraphOperation operation) {
        for (Map.Entry<String, String> module : modules.entrySet()) {
            String text = module.getValue();
            String rewritten = null;
            if (operation instanceof AvelGraphOperation.SetParameter set) rewritten = setDefault(text, set.parameter(), set.value());
            else if (operation instanceof AvelGraphOperation.Disable disable) rewritten = disable(text, disable.node());
            else if (operation instanceof AvelGraphOperation.Enable enable) rewritten = enable(text, enable.node());
            else if (operation instanceof AvelGraphOperation.Replace replace) rewritten = tweak(text, replace.node());
            if (rewritten != null) {
                module.setValue(rewritten);
                return true;
            }
        }
        return false;
    }

    private static String setDefault(String text, String option, double value) {
        Declaration declaration = AvelSourceScan.option(text, option);
        if (declaration == null) return null;
        String literal = literal(declaration, value);
        if (literal == null) return null;
        return text.substring(0, declaration.valueStart()) + literal + text.substring(declaration.valueEnd());
    }

    /** The literal of value as the option writes it, or null when the option doesn't allow value. */
    private static String literal(Declaration declaration, double value) {
        String type = declaration.type();
        if (type.equals("bool")) return value != 0.0 ? "true" : "false";
        Attribute values = declaration.attribute("values");
        if (values != null) {
            for (String allowed : values.arguments()) {
                if (Math.abs(Double.parseDouble(allowed.replace("u", "")) - value) < VALUE_TOLERANCE) return allowed;
            }
            return null;
        }
        Attribute range = declaration.attribute("range");
        if (range != null) {
            double minimum = Double.parseDouble(range.arguments().get(0));
            double step = Double.parseDouble(range.arguments().get(2));
            double steps = (value - minimum) / step;
            if (Math.abs(steps - Math.rint(steps)) > VALUE_TOLERANCE || value > Double.parseDouble(range.arguments().get(1)) + VALUE_TOLERANCE) return null;
            int decimals = Math.max(decimals(range.arguments().get(0)), decimals(range.arguments().get(2)));
            if (type.equals("float")) return String.format(Locale.ROOT, "%." + Math.max(decimals, 1) + "f", minimum + Math.rint(steps) * step);
        }
        if (type.equals("float")) {
            String plain = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
            return plain.contains(".") ? plain : plain + ".0";
        }
        if (value != Math.rint(value)) return null;
        String whole = Long.toString((long) value);
        return type.equals("uint") ? whole + "u" : whole;
    }

    private static int decimals(String literal) {
        int point = literal.indexOf('.');
        return point < 0 ? 0 : literal.length() - point - 1;
    }

    private static String disable(String text, String pass) {
        Declaration declaration = AvelSourceScan.pass(text, pass);
        if (declaration == null) return null;
        Attribute when = declaration.attribute("when");
        if (when == null) return insert(text, declaration.nameEnd(), " when(false)");
        return text.substring(0, when.start()) + "when(false)" + text.substring(when.end());
    }

    /** Only a pass the pack switched off with {@code when(false)} can be switched on in source. */
    private static String enable(String text, String pass) {
        Declaration declaration = AvelSourceScan.pass(text, pass);
        Attribute when = declaration == null ? null : declaration.attribute("when");
        if (when == null || !when.arguments().equals(List.of("false"))) return null;
        return remove(text, when);
    }

    private static String tweak(String text, AvelGraphNode node) {
        Declaration declaration = AvelSourceScan.pass(text, node.id());
        if (declaration == null) return null;
        String blend;
        String scale = null;
        if (node.work() instanceof AvelGraphWork.Fullscreen fullscreen) {
            AvelGraphRaster raster = fullscreen.raster();
            blend = raster.blend().equals(AvelGraphBlend.OFF) && raster.blendByResource().isEmpty() ? "" : blendText(raster);
            scale = scaleText(fullscreen.viewport());
        } else if (node.work() instanceof AvelGraphWork.SceneDraw draw) {
            AvelGraphRaster raster = draw.raster();
            boolean isHost = raster.blend().isHost();
            if (isHost && !raster.blendByResource().isEmpty()) return null;
            blend = isHost ? "" : blendText(raster);
        } else {
            return null;
        }
        List<Change> changes = new ArrayList<>();
        changes.add(change(declaration, "blend", blend));
        if (scale != null) changes.add(change(declaration, "scale", scale));
        changes.sort((first, second) -> Integer.compare(second.start(), first.start()));
        for (Change change : changes) text = text.substring(0, change.start()) + change.text() + text.substring(change.end());
        return text;
    }

    /** Puts attribute name with text in place of the declared one; an empty text drops it. */
    private static Change change(Declaration declaration, String name, String text) {
        Attribute attribute = declaration.attribute(name);
        if (attribute == null) return new Change(declaration.nameEnd(), declaration.nameEnd(), text.isEmpty() ? "" : " " + text);
        if (text.isEmpty()) return new Change(attribute.spaceStart(), attribute.end(), "");
        return new Change(attribute.start(), attribute.end(), text);
    }

    private static String blendText(AvelGraphRaster raster) {
        StringBuilder text = new StringBuilder("blend(").append(blendName(raster.blend()));
        raster.blendByResource().forEach((target, blend) -> text.append(", ").append(target).append(": ").append(blendName(blend)));
        return text.append(')').toString();
    }

    private static String blendName(AvelGraphBlend blend) {
        if (blend.equals(AvelGraphBlend.OFF)) return "off";
        if (blend.equals(AvelGraphBlend.ALPHA)) return "alpha";
        if (blend.equals(AvelGraphBlend.ADD)) return "add";
        boolean isUniform = blend.sourceColor() == blend.sourceAlpha() && blend.destinationColor() == blend.destinationAlpha();
        if (isUniform) return blend.sourceColor() + " " + blend.destinationColor();
        return blend.sourceColor() + " " + blend.destinationColor() + " " + blend.sourceAlpha() + " " + blend.destinationAlpha();
    }

    private static String scaleText(AvelGraphViewport viewport) {
        if (viewport.equals(AvelGraphViewport.FULL)) return "";
        if (viewport.x() == 0.0f && viewport.y() == 0.0f) return "scale(" + number(viewport.scale()) + ")";
        return "scale(" + number(viewport.scale()) + ", " + number(viewport.x()) + ", " + number(viewport.y()) + ")";
    }

    private static String number(float value) {
        String plain = new BigDecimal(Float.toString(value)).stripTrailingZeros().toPlainString();
        return plain.contains(".") ? plain : plain + ".0";
    }

    private static String insert(String text, int at, String inserted) {
        return text.substring(0, at) + inserted + text.substring(at);
    }

    private static String remove(String text, Attribute attribute) {
        return text.substring(0, attribute.spaceStart()) + text.substring(attribute.end());
    }

    private record Change(int start, int end, String text) {
    }

    /**
     * A top-level pass or option declaration: the end of its name, its attributes, and for an option its type and the
     * span of its default literal.
     */
    record Declaration(int nameEnd, String type, int valueStart, int valueEnd, List<Attribute> attributes) {
        Attribute attribute(String name) {
            for (Attribute attribute : this.attributes) {
                if (attribute.name().equals(name)) return attribute;
            }
            return null;
        }
    }

    /** {@code name(arguments)}; spaceStart is where the whitespace before it starts, for removing it cleanly. */
    record Attribute(String name, List<String> arguments, int spaceStart, int start, int end) {
    }
}
