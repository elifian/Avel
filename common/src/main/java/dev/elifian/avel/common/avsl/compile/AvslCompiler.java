package dev.elifian.avel.common.avsl.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.avsl.parse.AvslModule;
import dev.elifian.avel.common.avsl.parse.AvslModule.Declaration;
import dev.elifian.avel.common.avsl.parse.AvslModule.Layer;
import dev.elifian.avel.common.avsl.parse.AvslModule.Location;
import dev.elifian.avel.common.avsl.parse.AvslModule.Option;
import dev.elifian.avel.common.avsl.parse.AvslModule.OptionType;
import dev.elifian.avel.common.avsl.parse.AvslModule.Pass;
import dev.elifian.avel.common.avsl.parse.AvslModule.Setting;
import dev.elifian.avel.common.avsl.parse.AvslModule.Target;
import dev.elifian.avel.common.avsl.parse.AvslParser;
import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.pack.load.preprocess.AvelEnvironmentMacros;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class AvslCompiler {
    public static final String GENERATED_FOLDER = "avsl";
    private static final Set<String> CONDITION_WORDS = Set.of("defined", "true", "false");
    private static final Pattern HEX_COLOR = Pattern.compile("#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");

    public static final class Compilation {
        private final AvslCompiler compiler;
        private final Names names;
        private final List<CompiledPass> passes;
        private final JsonObject manifest;
        private final Map<String, String> files;

        private Compilation(AvslCompiler compiler, Names names, List<CompiledPass> passes, JsonObject manifest, Map<String, String> files) {
            this.compiler = compiler;
            this.names = names;
            this.passes = passes;
            this.manifest = manifest;
            this.files = files;
        }

        public JsonObject manifest() {
            return this.manifest;
        }

        public Map<String, String> files() {
            return this.files;
        }

        public boolean samplesRawShadowDepth() {
            for (CompiledPass compiled : this.passes) {
                if (compiled.filtersRawShadowDepth()) return true;
            }
            return false;
        }

        public Compilation withoutUnreadTargets(Predicate<String> isActive) {
            List<CompiledPass> running = activePasses(isActive);
            Set<String> unread = unreadTargets(running);
            while (dropUnobserved(running, unread)) unread = unreadTargets(running);
            JsonArray passJson = new JsonArray();
            Map<String, String> files = new LinkedHashMap<>(this.files);
            List<CompiledPass> kept = new ArrayList<>();
            for (CompiledPass compiled : running) {
                CompiledPass lowered = withoutWrites(compiled, unread, files);
                kept.add(lowered);
                passJson.add(lowered.json());
            }
            JsonObject manifest = this.manifest.deepCopy();
            manifest.add("passes", passJson);
            Set<String> tested = new HashSet<>();
            Set<Pass> keptPasses = new HashSet<>();
            for (CompiledPass compiled : kept) {
                tested.addAll(compiled.testedDimensions());
                keptPasses.add(compiled.pass());
            }
            removeDimensionFiles(files, keptPasses);
            if (manifest.has("dimensions")) {
                manifest.getAsJsonObject("dimensions").keySet().removeIf(dimension -> !tested.contains(dimension));
            }
            return new Compilation(this.compiler, this.names, kept, manifest, files);
        }

        private List<CompiledPass> activePasses(Predicate<String> isActive) {
            List<CompiledPass> running = new ArrayList<>();
            for (CompiledPass compiled : this.passes) {
                if (compiled.pass().when() == null || isActive.test(compiled.pass().when())) running.add(compiled);
            }
            return running;
        }

        private CompiledPass withoutWrites(CompiledPass compiled, Set<String> unread, Map<String, String> files) {
            Set<String> unreadWrites = new HashSet<>(compiled.writes());
            unreadWrites.retainAll(unread);
            Set<String> targetWrites = new HashSet<>(compiled.writes());
            targetWrites.retainAll(this.names.targets().keySet());
            if (unreadWrites.isEmpty() || unreadWrites.equals(targetWrites)) return compiled;
            return this.compiler.pass(compiled.pass(), this.names, files, unreadWrites);
        }

        private void removeDimensionFiles(Map<String, String> files, Set<Pass> keptPasses) {
            for (CompiledPass compiled : this.passes) {
                if (keptPasses.contains(compiled.pass())) continue;
                String stageFile = "/" + compiled.json().get("shader").getAsString() + ".";
                files.keySet().removeIf(path -> this.names.isDimension(path.substring(0, path.indexOf('/'))) && path.contains(stageFile));
            }
        }

        private Set<String> unreadTargets(List<CompiledPass> running) {
            Set<String> unread = new LinkedHashSet<>(this.names.targets().keySet());
            if (!this.names.module().targets.isEmpty()) unread.remove(this.names.module().targets.get(0).name());
            for (CompiledPass compiled : running) unread.removeAll(compiled.reads());
            return unread;
        }

        private static boolean dropUnobserved(List<CompiledPass> running, Set<String> unread) {
            return running.removeIf(compiled -> {
                Pass pass = compiled.pass();
                boolean isScreenDraw = !pass.isGeometry() && !pass.isShadow() && !pass.isFinal() && pass.compute() == null;
                return isScreenDraw && !compiled.writes().isEmpty() && unread.containsAll(compiled.writes());
            });
        }
    }

    private record CompiledPass(Pass pass, JsonObject json, Set<String> reads, Set<String> writes, boolean filtersRawShadowDepth, Set<String> testedDimensions) {
    }

    record Names(AvslModule module, Map<String, Target> targets, Set<String> images, Set<String> textures, Map<String, String> bufferMembers, Map<String, OptionType> options, Map<String, List<Declaration>> declarations, boolean isHardwareShadow, AvslMacros macros) {
        boolean isDimension(String name) {
            for (AvslModule.Dimension dimension : this.module.dimensions) {
                if (dimension.name().equals(name)) return true;
            }
            return false;
        }
    }

    private final List<String> problems;
    private final Set<String> pages;
    private final Map<String, Location> declaredNames = new HashMap<>();

    private AvslCompiler(Set<String> pages, List<String> problems) {
        this.pages = pages;
        this.problems = problems;
    }

    public static Compilation compile(String file, AvslParser.SourceReader reader, Set<String> pages, List<String> problems) throws IOException {
        AvslModule module = AvslParser.parse(file, reader, problems);
        return new AvslCompiler(pages, problems).lower(module);
    }

    private Compilation lower(AvslModule module) {
        JsonObject manifest = new JsonObject();
        manifest.add("options", options(module));
        manifest.add("roles", roles(module));
        manifest.add("world", settings(module.world, module));
        manifest.add("shadow", settings(module.shadow, module));
        manifest.add("uniforms", expressions(module, true));
        manifest.add("variables", expressions(module, false));
        manifest.add("targets", targets(module));
        manifest.add("images", images(module));
        manifest.add("buffers", buffers(module));
        manifest.add("textures", textures(module));
        JsonObject dimensions = dimensions(module);
        Names names = names(module);
        checkConditions(module, names);
        for (AvslModule.Shader shader : module.shaders) {
            problem(shader.location(), "shader blocks belong in core shader files (assets/<mod>/shaders/core/<name>.avsl), not in shader packs");
        }
        for (AvslModule.Sampler sampler : module.samplers) {
            problem(sampler.location(), "texture " + sampler.name() + " takes a quoted path in packs; shader texture units are for core shaders");
        }
        for (Target target : module.targets) {
            for (AvslModule.Scale scale : target.scales()) {
                if (scale.when() != null) {
                    validateCondition(scale.when(), target.location(), "target " + target.name(), names);
                }
            }
        }
        Map<String, String> files = new LinkedHashMap<>();
        List<CompiledPass> compiled = new ArrayList<>();
        JsonArray passes = new JsonArray();
        Set<String> passNames = new HashSet<>();
        for (Pass pass : module.passes) {
            if (!passNames.add(pass.name())) {
                problem(pass.location(), "pass " + pass.name().replace('/', '.') + " is declared twice; give screen passes names like composite.bloom");
                continue;
            }
            CompiledPass lowered = pass(pass, names, files, Set.of());
            compiled.add(lowered);
            passes.add(lowered.json());
        }
        for (AvslModule.Dimension declared : module.dimensions) {
            if (compiled.stream().noneMatch(pass -> pass.testedDimensions().contains(declared.name()))) {
                problem(declared.location(), "dimension " + declared.name() + " is declared, but no pass tests it with #ifdef " + declared.name() + " or if (" + declared.name() + ")");
            }
        }
        if (!module.dimensions.isEmpty()) manifest.add("dimensions", dimensions);
        manifest.add("passes", passes);
        if (!module.menu.isEmpty() || !module.layers.isEmpty()) manifest.add("menu", menu(module, names, files));
        return new Compilation(this, names, compiled, manifest, files);
    }

    private Names names(AvslModule module) {
        Map<String, Target> targets = new LinkedHashMap<>();
        for (Target target : module.targets) targets.put(target.name(), target);
        Set<String> images = new HashSet<>();
        for (AvslModule.Image image : module.images) images.add(image.name());
        Set<String> textures = new HashSet<>();
        for (AvslModule.Texture texture : module.textures) textures.add(texture.name());
        Map<String, String> members = new HashMap<>();
        for (AvslModule.Buffer buffer : module.buffers) {
            for (String member : buffer.memberNames()) {
                declare(member, buffer.location());
                members.put(member, buffer.name());
            }
        }
        Map<String, OptionType> options = new HashMap<>();
        for (Option option : module.options) options.put(option.name(), option.type());
        Map<String, List<Declaration>> declarations = new HashMap<>();
        for (Declaration declaration : module.declarations) {
            for (String name : declaration.names()) {
                Location clash = this.declaredNames.get(name);
                if (clash != null) problem(declaration.location(), name + " is already declared at " + clash);
                List<Declaration> named = declarations.computeIfAbsent(name, key -> new ArrayList<>());
                for (Declaration other : named) {
                    boolean isOtherBranch = !declaration.guard().isNone() && !other.guard().isNone() && !declaration.guard().equals(other.guard());
                    if (!isOtherBranch && (!declaration.isFunction() || !other.isFunction())) {
                        problem(declaration.location(), name + " is already declared at " + other.location());
                    }
                }
                named.add(declaration);
            }
        }
        Setting filtering = module.shadow.get("hardwareFiltering");
        boolean isHardwareShadow = filtering != null && filtering.value().equals("true");
        return new Names(module, targets, images, textures, members, options, declarations, isHardwareShadow, new AvslMacros(module));
    }

    private void checkConditions(AvslModule module, Names names) {
        Set<String> defined = new HashSet<>();
        for (String directive : module.directives) {
            for (String line : directive.split("\n")) {
                String[] words = line.strip().split("\\s+|\\(", 3);
                if (words.length > 1 && words[0].equals("#define")) defined.add(words[1]);
            }
        }
        for (AvslModule.Condition condition : module.conditions) {
            String text = condition.text().substring(1).strip();
            String expression = text.substring(text.split("[\\s(!]", 2)[0].length());
            for (AvslTokens.Token token : AvslTokens.tokenize(expression)) {
                String name = token.text();
                boolean isKnown = name.equals("defined") || names.options().containsKey(name) || names.isDimension(name) || defined.contains(name) || AvelEnvironmentMacros.isEnvironmentMacro(name);
                if (token.isIdentifier() && !isKnown) {
                    problem(condition.location(), name + " is not an option, a dimension, a #define of the pack or a macro Avel defines");
                }
            }
        }
    }

    private CompiledPass pass(Pass pass, Names names, Map<String, String> files, Set<String> unreadTargets) {
        validateStages(pass);
        AvslPassCompiler compiler = new AvslPassCompiler(names, pass, unreadTargets, this.problems);
        String shader = GENERATED_FOLDER + "/" + pass.name();
        Map<String, String> stages = compiler.compile();
        stages.forEach((extension, source) -> files.put(shader + "." + extension, source));
        if (!compiler.testedDimensions.isEmpty()) {
            for (AvslModule.Dimension dimension : names.module().dimensions) {
                stages.forEach((extension, source) -> files.put(dimension.name() + "/" + shader + "." + extension, defining(source, dimension.name())));
            }
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", pass.type());
        json.addProperty("shader", shader);
        if (pass.when() != null) {
            validateCondition(pass.when(), pass.location(), "pass " + pass.name().replace('/', '.'), names);
            json.addProperty("when", pass.when());
        }
        json.add("reads", strings(new ArrayList<>(compiler.reads)));
        json.add("writes", strings(new ArrayList<>(compiler.writes)));
        if (!pass.mipmaps().isEmpty()) {
            for (String target : pass.mipmaps()) {
                if (!names.targets().containsKey(target)) {
                    problem(pass.location(), "mipmaps names " + target + ", which is not a target");
                }
            }
            json.add("mipmaps", strings(pass.mipmaps()));
        }
        JsonElement blend = blend(pass, compiler.writes, names, unreadTargets);
        if (blend != null) json.add("blend", blend);
        if (!pass.groups().isEmpty() || !pass.scale().isEmpty()) {
            JsonObject dispatch = new JsonObject();
            if (!pass.groups().isEmpty()) dispatch.add("groups", numbers(pass.groups()));
            if (!pass.scale().isEmpty()) dispatch.add("scale", numbers(pass.scale()));
            json.add("dispatch", dispatch);
        }
        return new CompiledPass(pass, json, compiler.reads, compiler.writes, compiler.filtersRawShadowDepth, compiler.testedDimensions);
    }

    private static JsonElement blend(Pass pass, Set<String> writes, Names names, Set<String> unreadTargets) {
        if (pass.targetBlend().isEmpty()) return pass.blend() == null ? null : new JsonPrimitive(pass.blend());
        JsonObject blend = new JsonObject();
        if (pass.blend() != null) {
            for (String target : writes) {
                if (names.targets().containsKey(target)) blend.addProperty(target, pass.blend());
            }
        }
        pass.targetBlend().forEach((target, mode) -> {
            if (!unreadTargets.contains(target)) blend.addProperty(target, mode);
        });
        return blend;
    }

    private static String defining(String source, String macro) {
        int afterVersion = source.indexOf('\n') + 1;
        return source.substring(0, afterVersion) + "#define " + macro + "\n" + source.substring(afterVersion);
    }

    private JsonObject dimensions(AvslModule module) {
        JsonObject json = new JsonObject();
        for (AvslModule.Dimension declared : module.dimensions) {
            declare(declared.name(), declared.location());
            json.add(declared.name(), strings(declared.ids()));
        }
        return json;
    }

    private void validateStages(Pass pass) {
        String name = pass.name().replace('/', '.');
        boolean isScreen = !pass.isGeometry() && !pass.isShadow();
        if (pass.compute() != null) {
            if (!isScreen || pass.isFinal()) problem(pass.location(), "pass " + name + " can't be a compute pass");
            if (pass.groups().isEmpty() == pass.scale().isEmpty()) {
                problem(pass.location(), "compute pass " + name + " needs exactly one of groups(x, y, z) and scale(x, y)");
            }
            return;
        }
        if (pass.type().equals("setup")) problem(pass.location(), "setup passes must be compute passes");
        if (pass.fragment() == null) problem(pass.location(), "pass " + name + " needs a fragment block");
        if (!isScreen && pass.vertex() == null) problem(pass.location(), "pass " + name + " needs a vertex block");
        boolean hasPrimitiveStage = pass.tessEvaluation() != null || pass.geometry() != null;
        if (isScreen && hasPrimitiveStage) {
            problem(pass.location(), "pass " + name + " can't have tessellation or geometry blocks; gbuffers and shadow passes can");
        }
        if (!pass.groups().isEmpty() || !pass.scale().isEmpty()) {
            problem(pass.location(), "groups and scale are for compute passes");
        }
    }

    private void validateCondition(String condition, Location location, String subject, Names names) {
        Set<String> options = new HashSet<>();
        for (Option option : names.module().options) options.add(option.name());
        for (AvelGlslLexer.Token token : AvelGlslLexer.tokenize(condition)) {
            if (token.kind() != AvelGlslLexer.Kind.IDENTIFIER || options.contains(token.text()) || CONDITION_WORDS.contains(token.text())) {
                continue;
            }
            if (names.isDimension(token.text())) {
                problem(location, "when(...) of " + subject + " names dimension " + token.text() + ", but it is the same in every dimension; test it inside the blocks with #ifdef " + token.text() + " or if (" + token.text() + ")");
            } else {
                problem(location, "when(...) of " + subject + " names " + token.text() + ", which is not an option");
            }
        }
    }

    private JsonObject menu(AvslModule module, Names names, Map<String, String> files) {
        JsonObject menu = new JsonObject();
        JsonObject colors = new JsonObject();
        module.menu.forEach((key, setting) -> {
            if (Arrays.stream(AvelMenuColor.values()).noneMatch(color -> color.key().equals(key))) {
                problem(setting.location(), key + " is not a menu colour; use one of " + String.join(", ", Arrays.stream(AvelMenuColor.values()).map(AvelMenuColor::key).toList()));
            }
            validateHex(setting.location(), setting.value());
            colors.addProperty(key, setting.value());
        });
        menu.add("colors", colors);
        JsonArray layers = new JsonArray();
        Set<String> layerNames = new HashSet<>();
        for (Layer layer : module.layers) {
            if (!layerNames.add(layer.name())) {
                problem(layer.location(), "layer " + layer.name() + " is declared twice");
            }
            layers.add(layer(layer, names, files));
        }
        menu.add("layers", layers);
        return menu;
    }

    private JsonObject layer(Layer layer, Names names, Map<String, String> files) {
        JsonObject json = new JsonObject();
        if (layer.body() != null) {
            Pass shader = new Pass(layer.location(), "menu", "menu/" + layer.name(), null, null, Map.of(), List.of(), List.of(), List.of(), null, null, null, null, layer.body(), null);
            String path = GENERATED_FOLDER + "/" + shader.name();
            new AvslPassCompiler(names, shader, Set.of(), this.problems).compile().forEach((extension, source) -> files.put(path + "." + extension, source));
            json.addProperty("shader", path);
        } else if (layer.texture() != null) {
            json.addProperty("texture", layer.texture());
        } else if (layer.color().size() == 1) {
            validateHex(layer.location(), layer.color().get(0));
            json.addProperty("color", layer.color().get(0));
        } else {
            if (layer.color().size() != 2) {
                problem(layer.location(), "color of layer " + layer.name() + " is one colour or top and bottom");
            }
            for (String color : layer.color()) validateHex(layer.location(), color);
            json.add("color", strings(layer.color()));
        }
        addChoice(json, layer, "place", layer.place(), AvelMenuLayer.Placement.class);
        addChoice(json, layer, "blend", layer.blend(), AvelMenuLayer.Blend.class);
        addChoice(json, layer, "fit", layer.fit(), AvelMenuLayer.Fit.class);
        if (layer.fit() != null && layer.texture() == null) {
            problem(layer.location(), "fit only applies to texture layers");
        }
        if (layer.opacity() != null) {
            BigDecimal opacity = new BigDecimal(layer.opacity());
            if (opacity.signum() < 0 || opacity.compareTo(BigDecimal.ONE) > 0) {
                problem(layer.location(), "opacity of layer " + layer.name() + " must be from 0 to 1");
            }
            json.add("opacity", new JsonPrimitive(opacity));
        }
        for (String page : layer.pages()) {
            if (!this.pages.contains(page)) {
                problem(layer.location(), "layer " + layer.name() + " names page " + page + ", which is not a screen; use main or a key of screens in avel.json5");
            }
        }
        if (!layer.pages().isEmpty()) json.add("pages", strings(layer.pages()));
        return json;
    }

    private <E extends Enum<E>> void addChoice(JsonObject json, Layer layer, String key, String word, Class<E> type) {
        if (word == null) return;
        List<String> allowed = Arrays.stream(type.getEnumConstants()).map(value -> value.name().toLowerCase(Locale.ROOT)).toList();
        if (!allowed.contains(word)) {
            problem(layer.location(), key + " of layer " + layer.name() + " must be one of " + String.join(", ", allowed));
        }
        json.addProperty(key, word);
    }

    private void validateHex(Location location, String color) {
        if (!HEX_COLOR.matcher(color).matches()) {
            problem(location, "colours are written \"#RRGGBB\" or \"#AARRGGBB\", got " + color);
        }
    }

    private JsonObject options(AvslModule module) {
        JsonObject options = new JsonObject();
        for (Option option : module.options) {
            declare(option.name(), option.location());
            if (option.type() == OptionType.BOOL) {
                if (!option.value().equals("true") && !option.value().equals("false")) {
                    problem(option.location(), "bool option " + option.name() + " must default to true or false");
                    continue;
                }
                options.addProperty(option.name(), Boolean.parseBoolean(option.value()));
                continue;
            }
            JsonObject definition = new JsonObject();
            definition.add("value", number(option, option.value()));
            JsonArray values = new JsonArray();
            for (String value : option.values()) values.add(number(option, value));
            definition.add(option.isRange() ? "range" : "values", values);
            if (option.isSlider()) definition.addProperty("slider", true);
            options.add(option.name(), definition);
        }
        return options;
    }

    private JsonElement number(Option option, String text) {
        boolean isFloat = text.contains(".") || text.contains("e") || text.contains("E");
        if (option.type() == OptionType.INT && isFloat) {
            problem(option.location(), "int option " + option.name() + " has the non-integer value " + text);
        }
        String literal = option.type() != OptionType.FLOAT ? text : !isFloat ? text + ".0" : text.endsWith(".") ? text + "0" : text;
        try {
            return new JsonPrimitive(new BigDecimal(literal));
        } catch (NumberFormatException notANumber) {
            problem(option.location(), "option " + option.name() + " needs numbers, got " + text);
            return new JsonPrimitive(0);
        }
    }

    private JsonObject roles(AvslModule module) {
        JsonObject roles = new JsonObject();
        for (Option option : module.options) {
            if (option.role() != null) roles.addProperty(option.role(), option.name());
        }
        return roles;
    }

    private JsonObject settings(Map<String, Setting> settings, AvslModule module) {
        Set<String> options = new HashSet<>();
        for (Option option : module.options) options.add(option.name());
        JsonObject json = new JsonObject();
        settings.forEach((key, setting) -> {
            String value = setting.value();
            if (setting.isName()) {
                if (!options.contains(value) && !key.equals("clouds")) {
                    problem(setting.location(), key + " = " + value + ": " + value + " is not an option");
                }
                json.addProperty(key, value);
            } else if (value.equals("true") || value.equals("false")) {
                json.addProperty(key, Boolean.parseBoolean(value));
            } else {
                json.add(key, new JsonPrimitive(new BigDecimal(value)));
            }
        });
        return json;
    }

    private JsonObject expressions(AvslModule module, boolean isUniform) {
        JsonObject json = new JsonObject();
        for (AvslModule.Expression expression : module.expressions) {
            if (expression.isUniform() != isUniform) continue;
            declare(expression.name(), expression.location());
            JsonObject definition = new JsonObject();
            definition.addProperty("type", expression.type());
            definition.addProperty("value", expression.value());
            json.add(expression.name(), definition);
        }
        return json;
    }

    private JsonObject targets(AvslModule module) {
        JsonObject json = new JsonObject();
        for (Target target : module.targets) {
            declare(target.name(), target.location());
            JsonObject definition = new JsonObject();
            definition.addProperty("format", target.format());
            if (target.isShadow()) definition.addProperty("shadow", true);
            if (target.clear() != null && target.clear().isEmpty()) definition.addProperty("clear", false);
            else if (target.clear() != null) definition.add("clear", numbers(target.clear()));
            if (!target.scales().isEmpty()) definition.add("scale", scales(target.scales()));
            if (!target.size().isEmpty()) definition.add("size", numbers(target.size()));
            json.add(target.name(), definition);
        }
        return json;
    }

    private static JsonElement scales(List<AvslModule.Scale> scales) {
        AvslModule.Scale first = scales.get(0);
        if (scales.size() == 1 && first.when() == null) return numbers(first.size());
        JsonArray json = new JsonArray();
        for (AvslModule.Scale scale : scales) {
            JsonObject alternative = new JsonObject();
            if (scale.when() != null) alternative.addProperty("when", scale.when());
            alternative.add("scale", numbers(scale.size()));
            json.add(alternative);
        }
        return json;
    }

    private JsonObject images(AvslModule module) {
        JsonObject json = new JsonObject();
        for (AvslModule.Image image : module.images) {
            declare(image.name(), image.location());
            JsonObject definition = new JsonObject();
            definition.addProperty("format", image.format());
            if (!image.size().isEmpty()) definition.add("size", numbers(image.size()));
            if (!image.scale().isEmpty()) definition.add("scale", numbers(image.scale()));
            if (image.keep()) definition.addProperty("clear", false);
            json.add(image.name(), definition);
        }
        return json;
    }

    private JsonObject buffers(AvslModule module) {
        JsonObject json = new JsonObject();
        for (AvslModule.Buffer buffer : module.buffers) {
            declare(buffer.name(), buffer.location());
            JsonObject definition = new JsonObject();
            definition.add("size", new JsonPrimitive(new BigDecimal(buffer.size())));
            if (!buffer.scale().isEmpty()) definition.add("scale", numbers(buffer.scale()));
            json.add(buffer.name(), definition);
        }
        return json;
    }

    private JsonObject textures(AvslModule module) {
        JsonObject json = new JsonObject();
        for (AvslModule.Texture texture : module.textures) {
            declare(texture.name(), texture.location());
            if (texture.format() == null) {
                json.addProperty(texture.name(), texture.path());
                continue;
            }
            JsonObject definition = new JsonObject();
            definition.addProperty("file", texture.path());
            definition.addProperty("format", texture.format());
            definition.add("size", numbers(texture.size()));
            definition.addProperty("pixelFormat", texture.pixelFormat());
            definition.addProperty("pixelType", texture.pixelType());
            json.add(texture.name(), definition);
        }
        return json;
    }

    private void declare(String name, Location location) {
        Location previous = this.declaredNames.putIfAbsent(name, location);
        if (previous != null) problem(location, name + " is already declared at " + previous);
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) array.add(value);
        return array;
    }

    private static JsonArray numbers(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) array.add(new JsonPrimitive(new BigDecimal(value)));
        return array;
    }

    private void problem(Location location, String message) {
        this.problems.add(location + ": " + message);
    }
}
