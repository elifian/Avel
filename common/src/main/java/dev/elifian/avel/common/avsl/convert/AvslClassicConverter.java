package dev.elifian.avel.common.avsl.convert;

import dev.elifian.avel.common.avsl.convert.AvslClassicNamespace.Entry;
import dev.elifian.avel.common.avsl.convert.AvslClassicProperties.TargetScale;
import dev.elifian.avel.common.avsl.convert.AvslClassicStage.Declaration;
import dev.elifian.avel.common.avsl.convert.AvslClassicStage.Output;
import dev.elifian.avel.common.avsl.convert.AvslClassicStage.Varying;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.AvelPackKey;
import dev.elifian.avel.common.pack.compat.AvelCompatSections;
import dev.elifian.avel.common.pack.compat.AvelInferredCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompatMapping;
import dev.elifian.avel.common.pack.compat.AvelPackFile;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.load.include.AvelIncludePaths;
import dev.elifian.avel.common.pack.load.preprocess.AvelEnvironmentMacros;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPackProperties.AvelExpressionBinding;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.runtime.texture.target.AvelTextureFormats;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AvslClassicConverter {
    public record Conversion(Map<String, byte[]> files, List<String> notes) {
    }

    public enum Step {
        READING, PROGRAMS, MODULES, WRITING
    }

    public interface Progress {
        void update(Step step, int done, int total);
    }

    private record Variant(String folder, AvslClassicStage vertex, AvslClassicStage fragment, List<GuardedBuffers> drawBuffers, String vertexMain, String fragmentMain) {
    }

    private record GuardedBuffers(String guard, int[] buffers) {
    }

    private static final String SHADERS = "shaders/";
    private static final String PROPERTIES = "shaders/shaders.properties";
    private static final String REPORT = "CONVERSION.md";
    private static final String MODULE_FOLDER = "avsl/";
    private static final int REPORTED_PLACES = 5;
    private static final Pattern PROGRAM_FILE = Pattern.compile("(gbuffers_\\w+|dh_(?:terrain|water|shadow)|shadow(?:_solid|_cutout)?|(?:begin|shadowcomp|prepare|deferred|composite)\\d*|final)\\.(vsh|fsh|gsh|tcs|tes)");
    private static final Pattern SCREEN_PROGRAM = Pattern.compile("(begin|shadowcomp|prepare|deferred|composite)(\\d*)");
    private static final Pattern DRAW_BUFFERS = Pattern.compile("DRAWBUFFERS\\s*:\\s*([0-9A-Fa-f]+)");
    private static final Pattern RENDER_TARGETS = Pattern.compile("RENDERTARGETS\\s*:\\s*([0-9,\\s]+)");
    private static final List<String> PROGRAM_ORDER = List.of("gbuffers", "shadow", "begin", "shadowcomp", "prepare", "deferred", "composite", "final");
    private static final List<String> PIPELINE_PREFIXES = List.of("colortex", "shadowcolor", "shadowtex", "depthtex", "gcolor", "gdepth", "gnormal", "composite", "gaux");
    private static final Set<String> CODE_EXTENSIONS = Set.of("vsh", "fsh", "gsh", "csh", "tcs", "tes", "glsl", "inc");
    private static final Set<String> CONVERTED_FILES = Set.of("shaders.properties", "dimension.properties");
    private static final List<String> WORLD_SETTINGS = List.of("sun", "moon", "stars", "sky", "clouds", "weather", "weatherParticles", "dynamicHandLight", "vignette", "underwaterOverlay", "separateAo", "oldLighting", "separateEntityDraws");
    private static final Map<String, String> SHADOW_SETTINGS = new LinkedHashMap<>();
    private static final Set<String> CONSTANT_SETTINGS = Set.of("sunPathRotation", "shadowMapResolution", "shadowDistance", "shadowDistanceRenderMul", "entityShadowDistanceMul", "shadowHardwareFiltering");
    private static final Map<String, String> VANILLA_DIMENSIONS = Map.of("world0", "minecraft:overworld", "world-1", "minecraft:the_nether", "world1", "minecraft:the_end");
    private static final Map<String, String> VANILLA_DIMENSION_NAMES = Map.of("world0", "OVERWORLD", "world-1", "NETHER", "world1", "END");

    static {
        SHADOW_SETTINGS.put("resolution", "shadowMapResolution");
        SHADOW_SETTINGS.put("distance", "shadowDistance");
        SHADOW_SETTINGS.put("renderDistanceMul", "shadowDistanceRenderMul");
        SHADOW_SETTINGS.put("entityDistanceMul", "entityShadowDistanceMul");
        SHADOW_SETTINGS.put("hardwareFiltering", "shadowHardwareFiltering");
        SHADOW_SETTINGS.put("terrain", "shadowTerrain");
        SHADOW_SETTINGS.put("translucent", "shadowTranslucent");
        SHADOW_SETTINGS.put("entities", "shadowEntities");
        SHADOW_SETTINGS.put("player", "shadowPlayer");
        SHADOW_SETTINGS.put("blockEntities", "shadowBlockEntities");
        SHADOW_SETTINGS.put("distant", AvelDistantHorizonsPrograms.SHADOW_FLAG);
    }

    private final AvelPackSource source;
    private final AvelPackProperties properties;
    private final AvelPackConstants constants;
    private final Map<String, String> temporalOptions;
    private final List<String> notes = new ArrayList<>();
    private final AvslClassicOptions options;
    private final AvslClassicProperties classicProperties;
    private final AvslClassicTextures textures = new AvslClassicTextures(this.notes);
    private final AvslClassicStage.Pack stagePack;
    private final AvslClassicNamespace namespace;
    private final Map<String, String> environment;
    private final Map<String, String> dimensions = new LinkedHashMap<>();
    private final Set<Integer> colorTargets = new TreeSet<>();
    private final Set<Integer> shadowTargets = new TreeSet<>();
    private final Set<String> rawUniforms = new LinkedHashSet<>();
    private final Map<String, String> unknownUniforms = new LinkedHashMap<>();
    private final Map<String, String> codeConstants = new HashMap<>();
    private final StringBuilder passes = new StringBuilder();
    private final Map<String, Set<Integer>> writtenColorBuffers = new HashMap<>();

    private AvslClassicConverter(AvelPackSource source, AvelPack pack, Map<String, String> temporalOptions) {
        this.source = source;
        this.temporalOptions = temporalOptions;
        this.properties = pack.properties();
        this.constants = pack.constants();
        this.options = new AvslClassicOptions(pack, temporalOptions, this.notes);
        this.classicProperties = new AvslClassicProperties(this.properties, this.options, this.notes);
        Set<String> customUniforms = new LinkedHashSet<>();
        for (AvelExpressionBinding uniform : this.properties.customUniforms()) customUniforms.add(uniform.name());
        for (AvelExpressionBinding variable : this.properties.variables()) customUniforms.add(variable.name());
        boolean isShadowHardwareFiltered = this.constants.flag("shadowHardwareFiltering", false)
                || this.constants.flag("shadowHardwareFiltering0", false) || this.constants.flag("shadowHardwareFiltering1", false);
        this.stagePack = new AvslClassicStage.Pack(this.options.constantNames, customUniforms, isShadowHardwareFiltered, this.textures.volumeTextures, this.options.defaults);
        this.namespace = new AvslClassicNamespace(customUniforms, this.notes);
        Map<String, String> environment = new LinkedHashMap<>(AvelEnvironmentMacros.standardWithOverrides(Map.of(), AvelPackFeature.all()));
        environment.keySet().removeAll(AvelDistantHorizonsPrograms.MACROS.keySet());
        this.environment = environment;
    }

    public static Path convert(Path packPath, Progress progress) throws IOException, AvelPackException {
        Conversion conversion;
        try (AvelPackSource source = AvelPackLoader.open(packPath)) {
            AvelPack pack = classicPack(source, progress);
            List<AvelPackCompatMapping> mappings = AvelPackCompat.readMappings(packPath.getFileName().toString());
            conversion = convert(source, pack, AvelPackCompat.section(AvelPackFile.of(packPath), pack, mappings, AvelCompatSections.TEMPORAL_UPSCALE), progress);
        }
        Path output = outputFolder(packPath);
        int written = 0;
        for (Map.Entry<String, byte[]> file : conversion.files().entrySet()) {
            progress.update(Step.WRITING, written++, conversion.files().size());
            Path target = output.resolve(file.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
        }
        return output;
    }

    public static Conversion convert(AvelPackSource source, Progress progress) throws IOException, AvelPackException {
        return convert(source, classicPack(source, progress), null, progress);
    }

    private static Conversion convert(AvelPackSource source, AvelPack pack, Map<String, String> temporalOptions, Progress progress) throws IOException, AvelPackException {
        if (temporalOptions == null) {
            temporalOptions = AvelInferredCompat.mapping(AvelPackKey.of(source.name()), pack, source).section(AvelCompatSections.TEMPORAL_UPSCALE);
        }
        return new AvslClassicConverter(source, pack, temporalOptions == null ? Map.of() : temporalOptions).run(progress);
    }

    private static AvelPack classicPack(AvelPackSource source, Progress progress) throws IOException, AvelPackException {
        progress.update(Step.READING, 0, 1);
        AvelPack pack = AvelPackLoader.load(source, Map.of(), Map.of(), null, AvelDistantHorizonsPrograms.MACROS, AvelPackFeature.all());
        if (pack.isNative()) throw new AvelPackException(source.name() + " is already a native pack", List.of());
        return pack;
    }

    static boolean isPipelineSetting(String name) {
        for (String prefix : PIPELINE_PREFIXES) {
            if (name.startsWith(prefix)) return true;
        }
        return false;
    }

    private static Path outputFolder(Path packPath) throws IOException {
        String name = packPath.getFileName().toString().replaceFirst("(?i)\\.zip$", "") + " AVSL";
        Path output = packPath.resolveSibling(name);
        for (int copy = 2; Files.exists(output) && !Files.exists(output.resolve(REPORT)); copy++) {
            output = packPath.resolveSibling(name + " " + copy);
        }
        return output;
    }

    private Conversion run(Progress progress) throws IOException {
        if (this.source.exists(PROPERTIES)) this.classicProperties.readConditions(this.source.read(PROPERTIES));
        this.classicProperties.applyTemporalSwitches(this.temporalOptions);
        Map<String, Set<String>> programs = findPrograms();
        this.namespace.add(new Declaration("glPosition", "glPosition", "vec4 glPosition;", null, null), "", "");
        List<String> names = new ArrayList<>(programs.keySet());
        names.sort(Comparator.comparingInt(AvslClassicConverter::programRank).thenComparingInt(AvslClassicConverter::programNumber).thenComparing(name -> name));
        this.textures.collect(this.properties);
        for (int i = 0; i < names.size(); i++) {
            progress.update(Step.PROGRAMS, i, names.size());
            convertProgram(names.get(i), programs.get(names.get(i)));
        }
        progress.update(Step.MODULES, 0, 1);
        this.classicProperties.noteUnconverted();
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("pack.avsl", packSource(files).getBytes(StandardCharsets.UTF_8));
        files.put("avel.json5", this.options.manifest().getBytes(StandardCharsets.UTF_8));
        copyDataFiles(files);
        files.put(REPORT, report().getBytes(StandardCharsets.UTF_8));
        return new Conversion(files, List.copyOf(this.notes));
    }

    private Map<String, Set<String>> findPrograms() {
        Set<String> folders = new LinkedHashSet<>(VANILLA_DIMENSIONS.keySet());
        folders.addAll(this.properties.dimensions().keySet());
        Map<String, Set<String>> programs = new LinkedHashMap<>();
        for (String path : this.source.list("shaders")) {
            String relative = path.substring(SHADERS.length());
            int slash = relative.lastIndexOf('/');
            String folder = slash < 0 ? "" : relative.substring(0, slash);
            String file = relative.substring(slash + 1);
            if (!folder.isEmpty() && !folders.contains(folder)) continue;
            Matcher program = PROGRAM_FILE.matcher(file);
            if (program.matches() && program.group(1).startsWith("gbuffers_") && AvelProgramKind.byFileName(program.group(1)) == null) {
                String skipped = program.group(1) + " is not a program Avel draws; skipped";
                if (!this.notes.contains(skipped)) this.notes.add(skipped);
            } else if (program.matches()) {
                programs.computeIfAbsent(program.group(1), name -> new TreeSet<>()).add(folder);
                if (!folder.isEmpty()) this.dimensions.computeIfAbsent(folder, this::dimensionName);
            } else if (file.endsWith(".csh")) {
                this.notes.add(relative + ": compute programs are not converted; write them as compute passes");
            }
        }
        return programs;
    }

    private String dimensionName(String folder) {
        String name = VANILLA_DIMENSION_NAMES.getOrDefault(folder, folder.toUpperCase().replaceAll("[^A-Z0-9_]", "_"));
        return this.options.contains(name) ? "DIM_" + name : name;
    }

    private static int programRank(String name) {
        Matcher screen = SCREEN_PROGRAM.matcher(name);
        if (screen.matches()) return PROGRAM_ORDER.indexOf(screen.group(1));
        return PROGRAM_ORDER.indexOf(name.startsWith("gbuffers_") || isDistantHorizons(name) && !writesShadowTargets(name) ? "gbuffers" : writesShadowTargets(name) ? "shadow" : name);
    }

    private static int programNumber(String name) {
        Matcher screen = SCREEN_PROGRAM.matcher(name);
        return screen.matches() && !screen.group(2).isEmpty() ? Integer.parseInt(screen.group(2)) : -1;
    }

    private static String passName(String program) {
        if (program.startsWith("gbuffers_")) return "gbuffers." + program.substring("gbuffers_".length());
        if (program.startsWith("shadow_")) return "shadow." + program.substring("shadow_".length());
        if (program.equals(AvelDistantHorizonsPrograms.SHADOW)) return "shadow.dh";
        if (isDistantHorizons(program)) return "gbuffers." + program;
        Matcher screen = SCREEN_PROGRAM.matcher(program);
        if (screen.matches() && !screen.group(2).isEmpty()) return screen.group(1) + ".step" + screen.group(2);
        return program;
    }

    private static boolean writesShadowTargets(String program) {
        return program.startsWith("shadow") || program.equals(AvelDistantHorizonsPrograms.SHADOW);
    }

    private static boolean isDistantHorizons(String program) {
        return program.startsWith("dh_");
    }

    private static boolean isGeometry(String program) {
        return program.startsWith("gbuffers_") || isDistantHorizons(program) || writesShadowTargets(program) && !program.startsWith("shadowcomp");
    }

    private static String textureStage(String program) {
        if (program.startsWith("gbuffers_")) return "gbuffers";
        if (program.startsWith("shadowcomp")) return "shadowcomp";
        if (writesShadowTargets(program)) return "shadow";
        if (isDistantHorizons(program)) return "gbuffers";
        for (String stage : List.of("prepare", "begin", "deferred")) {
            if (program.startsWith(stage)) return stage;
        }
        return "composite";
    }

    private static String path(String folder, String file) {
        return SHADERS + (folder.isEmpty() ? "" : folder + "/") + file;
    }

    private void convertProgram(String name, Set<String> folders) throws IOException {
        List<Variant> variants = new ArrayList<>();
        for (String folder : folders) {
            String vertexPath = path(folder, name + ".vsh");
            String fragmentPath = path(folder, name + ".fsh");
            if (!this.source.exists(vertexPath) || !this.source.exists(fragmentPath)) {
                this.notes.add(AvelIncludePaths.displayName(fragmentPath) + ": a program needs both .vsh and .fsh; skipped");
                continue;
            }
            noteExtraStages(folder, name);
            variants.add(variant(name, folder, vertexPath, fragmentPath));
        }
        if (!variants.isEmpty()) appendPass(name, variants);
    }

    private void noteExtraStages(String folder, String program) {
        for (String extension : List.of("gsh", "tcs", "tes")) {
            String stagePath = path(folder, program + "." + extension);
            if (this.source.exists(stagePath)) {
                this.notes.add(AvelIncludePaths.displayName(stagePath) + ": classic geometry and tessellation stages are not converted; write them as AvelSL blocks");
            }
        }
    }

    private Variant variant(String program, String folder, String vertexPath, String fragmentPath) throws IOException {
        String dimension = folder.isEmpty() ? "" : this.dimensions.get(folder);
        String tag = program + (dimension.isEmpty() ? "" : "_" + dimension.toLowerCase());
        AvslClassicStage vertex = stage(vertexPath, AvelShaderStage.VERTEX, tag + "_vsh", program, folder, preprocessor(AvelShaderStage.VERTEX, program));
        AvslClassicPreprocessor fragmentPreprocessor = preprocessor(AvelShaderStage.FRAGMENT, program);
        AvslClassicStage fragment = stage(fragmentPath, AvelShaderStage.FRAGMENT, tag + "_fsh", program, folder, fragmentPreprocessor);
        Map<String, String> vertexRenames = this.namespace.register(vertex, tag, dimension);
        Map<String, String> fragmentRenames = this.namespace.register(fragment, tag, dimension);
        List<GuardedBuffers> drawBuffers = new ArrayList<>();
        for (AvslClassicPreprocessor.DrawBuffers comment : fragmentPreprocessor.drawBuffers) {
            int[] buffers = drawBuffers(comment.comment());
            if (buffers != null) drawBuffers.add(new GuardedBuffers(comment.guard(), buffers));
        }
        markWrittenColorBuffers(program, folder, drawBuffers);
        vertex.renameVaryings(vertexRenames);
        fragment.renameVaryings(fragmentRenames);
        return new Variant(folder, vertex, fragment, drawBuffers, tag + "_vsh", tag + "_fsh");
    }

    private void markWrittenColorBuffers(String program, String folder, List<GuardedBuffers> drawBuffers) {
        if (isGeometry(program) || this.classicProperties.isConditional(program) || drawBuffers.isEmpty()) return;
        Set<Integer> written = this.writtenColorBuffers.computeIfAbsent(writtenBuffersKey(program, folder), ignored -> new HashSet<>());
        for (int buffer : drawBuffers.get(0).buffers()) {
            if (isWrittenByEveryAlternative(buffer, drawBuffers)) written.add(buffer);
        }
    }

    private static boolean isWrittenByEveryAlternative(int buffer, List<GuardedBuffers> drawBuffers) {
        for (GuardedBuffers alternative : drawBuffers) {
            if (Arrays.stream(alternative.buffers()).noneMatch(written -> written == buffer)) return false;
        }
        return true;
    }

    private Set<Integer> writtenColorBuffers(String program, String folder) {
        if (isGeometry(program)) return Set.of();
        return this.writtenColorBuffers.getOrDefault(writtenBuffersKey(program, folder), Set.of());
    }

    private static String writtenBuffersKey(String program, String folder) {
        Matcher screen = SCREEN_PROGRAM.matcher(program);
        return (screen.matches() ? screen.group(1) : program) + "/" + folder;
    }

    private AvslClassicPreprocessor preprocessor(AvelShaderStage stage, String program) {
        Map<String, String> macros = new LinkedHashMap<>(this.environment);
        macros.put(stage.define(), "");
        boolean isLodProgram = isDistantHorizons(program);
        if (isLodProgram) macros.putAll(AvelDistantHorizonsPrograms.MACROS);
        Set<String> runtimeMacros = isLodProgram ? Set.of() : Set.of(AvelDistantHorizonsPrograms.MACRO);
        return new AvslClassicPreprocessor(this.source, this.options.defineNames, macros, runtimeMacros, this.notes);
    }

    private AvslClassicStage stage(String path, AvelShaderStage kind, String mainName, String program, String folder, AvslClassicPreprocessor preprocessor) throws IOException {
        String text = preprocessor.run(path);
        this.options.collectValueMacros(preprocessor);
        Map<String, String> samplers = this.textures.samplers(textureStage(program), writtenColorBuffers(program, folder));
        AvslClassicStage stage = new AvslClassicStage(text, kind == AvelShaderStage.VERTEX, mainName, AvelIncludePaths.displayName(path), this.stagePack, samplers, this.notes);
        this.rawUniforms.addAll(stage.rawUniforms);
        claimUnknownUniforms(stage);
        this.codeConstants.putAll(stage.constants);
        return stage;
    }

    private static int[] drawBuffers(String comment) {
        Matcher targets = RENDER_TARGETS.matcher(comment);
        if (targets.find()) {
            List<Integer> indices = new ArrayList<>();
            for (String part : targets.group(1).split("[,\\s]+")) {
                if (!part.isEmpty()) indices.add(Integer.parseInt(part));
            }
            return indices.isEmpty() ? null : indices.stream().mapToInt(Integer::intValue).toArray();
        }
        Matcher buffers = DRAW_BUFFERS.matcher(comment);
        if (!buffers.find()) return null;
        String digits = buffers.group(1);
        int[] indices = new int[digits.length()];
        for (int i = 0; i < digits.length(); i++) indices[i] = Character.digit(digits.charAt(i), 16);
        return indices;
    }

    private void appendPass(String program, List<Variant> variants) {
        StringBuilder pass = new StringBuilder("pass ").append(passName(program));
        String when = this.classicProperties.when(program);
        if (when != null) pass.append(" when(").append(when).append(')');
        String blend = this.classicProperties.blend(program, writesShadowTargets(program) ? "scolor" : "ctex");
        if (blend != null) pass.append(" blend(").append(blend).append(')');
        Set<String> mipmaps = mipmaps(variants);
        if (!mipmaps.isEmpty()) pass.append(" mipmaps(").append(String.join(", ", mipmaps)).append(')');
        pass.append(" {\n    vertex {\n");
        appendVariants(pass, variants, variant -> "        " + variant.vertexMain() + "();\n");
        pass.append("        position = glPosition;\n");
        List<Varying> copied = copiedVaryings(variants);
        for (Varying varying : copied) {
            String declaration = "        out " + varying.qualifiedType() + " v_" + varying.name() + varying.array() + " = " + varying.name() + ";\n";
            pass.append(guarded(declaration, this.namespace.varyingGuard(varying.name())));
        }
        pass.append("    }\n    fragment {\n");
        for (Varying varying : copied) {
            pass.append(guarded("        " + varying.name() + " = v_" + varying.name() + ";\n", this.namespace.varyingGuard(varying.name())));
        }
        appendVariants(pass, variants, variant -> fragmentBody(program, variant));
        pass.append("    }\n}\n\n");
        this.passes.append(pass);
    }

    private static List<Varying> copiedVaryings(List<Variant> variants) {
        Map<String, Varying> outputs = new LinkedHashMap<>();
        Set<String> inputs = new LinkedHashSet<>();
        for (Variant variant : variants) {
            for (Varying varying : variant.vertex().varyings) outputs.putIfAbsent(varying.name(), varying);
            for (Varying varying : variant.fragment().varyings) inputs.add(varying.name());
        }
        List<Varying> copied = new ArrayList<>();
        for (Varying varying : outputs.values()) {
            if (inputs.contains(varying.name())) copied.add(varying);
        }
        return copied;
    }

    private void appendVariants(StringBuilder pass, List<Variant> variants, Function<Variant, String> body) {
        if (variants.size() == 1 && variants.get(0).folder().isEmpty()) {
            pass.append(body.apply(variants.get(0)));
            return;
        }
        Variant root = null;
        boolean isFirst = true;
        for (Variant variant : variants) {
            if (variant.folder().isEmpty()) {
                root = variant;
                continue;
            }
            pass.append(isFirst ? "#if defined(" : "#elif defined(").append(this.dimensions.get(variant.folder())).append(")\n");
            pass.append(body.apply(variant));
            isFirst = false;
        }
        if (root != null) pass.append("#else\n").append(body.apply(root));
        pass.append("#endif\n");
    }

    private String fragmentBody(String program, Variant variant) {
        StringBuilder body = new StringBuilder("        ").append(variant.fragmentMain()).append("();\n");
        List<GuardedBuffers> alternatives = variant.drawBuffers();
        if (alternatives.isEmpty()) {
            body.append(writes(program, variant, null));
        } else if (alternatives.size() == 1 && alternatives.get(0).guard() == null) {
            body.append(writes(program, variant, alternatives.get(0).buffers()));
        } else {
            appendWriteChain(body, program, variant, alternatives);
        }
        this.colorTargets.addAll(variant.vertex().colorTargets);
        this.colorTargets.addAll(variant.fragment().colorTargets);
        this.shadowTargets.addAll(variant.vertex().shadowTargets);
        this.shadowTargets.addAll(variant.fragment().shadowTargets);
        return body.toString();
    }

    private void appendWriteChain(StringBuilder body, String program, Variant variant, List<GuardedBuffers> alternatives) {
        boolean isOpen = false;
        boolean isCovered = false;
        for (int i = alternatives.size() - 1; i >= 0 && !isCovered; i--) {
            GuardedBuffers alternative = alternatives.get(i);
            if (alternative.guard() == null) {
                if (isOpen) body.append("#else\n");
                isCovered = true;
            } else {
                body.append(isOpen ? "#elif " : "#if ").append(alternative.guard()).append('\n');
                isOpen = true;
            }
            body.append(writes(program, variant, alternative.buffers()));
        }
        if (!isCovered) body.append("#else\n").append(writes(program, variant, null));
        if (isOpen) body.append("#endif\n");
    }

    private String writes(String program, Variant variant, int[] drawBuffers) {
        StringBuilder writes = new StringBuilder();
        for (Output output : new TreeMap<>(variant.fragment().outputs).values()) {
            int buffer = drawBuffers == null ? output.location() : output.location() < drawBuffers.length ? drawBuffers[output.location()] : -1;
            if (buffer < 0) continue;
            if (program.equals("final") && output.location() != 0) {
                this.notes.add(program + ".fsh: final writes only the screen; output " + output.name() + " dropped");
                continue;
            }
            String value = AvelGlslTypes.convertAttribute(output.type(), "vec4", output.name());
            writes.append("        ").append(targetName(program, buffer)).append(" = ").append(value == null ? output.name() : value).append(";\n");
        }
        if (writes.isEmpty()) {
            int buffer = drawBuffers != null && drawBuffers.length > 0 ? drawBuffers[0] : 0;
            this.notes.add(program + ".fsh: writes no output, but an AvelSL pass needs one; it writes zero to " + targetName(program, buffer));
            writes.append("        ").append(targetName(program, buffer)).append(" = vec4(0.0);\n");
        }
        Output albedo = variant.fragment().outputs.get(0);
        if (albedo == null || !albedo.type().equals("vec4") || !isGeometry(program)) return writes.toString();
        return "        if (fragment.alphaTested && !(" + albedo.name() + ".a > 0.1)) discard;\n" + writes;
    }

    private String targetName(String program, int buffer) {
        if (program.equals("final")) return "screen.color";
        if (writesShadowTargets(program)) {
            this.shadowTargets.add(buffer);
            return "scolor" + buffer;
        }
        this.colorTargets.add(buffer);
        return "ctex" + buffer;
    }

    private static String guarded(String text, String guard) {
        return guard == null ? text : "#if " + guard + "\n" + text + "#endif\n";
    }

    private Set<String> mipmaps(List<Variant> variants) {
        Set<String> mipmaps = new TreeSet<>();
        for (Variant variant : variants) {
            for (AvslClassicStage stage : List.of(variant.vertex(), variant.fragment())) {
                for (Map.Entry<String, String> constant : stage.constants.entrySet()) {
                    addMipmap(mipmaps, constant.getKey(), constant.getValue());
                }
            }
        }
        return mipmaps;
    }

    private void addMipmap(Set<String> mipmaps, String constant, String value) {
        if (!constant.endsWith("MipmapEnabled") || !value.equals("true")) return;
        int index = AvslClassicProperties.bufferIndex(constant.substring(0, constant.length() - "MipmapEnabled".length()));
        if (index < 0) return;
        this.colorTargets.add(index);
        mipmaps.add("ctex" + index);
    }

    private String packSource(Map<String, byte[]> files) {
        StringBuilder text = new StringBuilder("// Converted from ").append(this.source.name()).append(" by Avel. ").append(REPORT).append(" lists what needs a hand.\n\n");
        this.options.appendDeclarations(text);
        appendDimensions(text);
        appendTargets(text);
        for (String texture : this.textures.declarations) text.append(texture).append('\n');
        if (!this.textures.declarations.isEmpty()) text.append('\n');
        appendExpressions(text);
        appendSettings(text);
        if (!this.rawUniforms.isEmpty()) {
            text.append("raw {\n");
            for (String uniform : this.rawUniforms) text.append("    ").append(uniform).append('\n');
            text.append("}\n\n");
        }
        appendModules(text, files);
        text.append(this.passes);
        return text.toString();
    }

    private void claimUnknownUniforms(AvslClassicStage stage) {
        for (Map.Entry<String, String> uniform : stage.unknownUniforms.entrySet()) {
            String name = uniform.getKey();
            String text = uniform.getValue();
            String raw = this.unknownUniforms.get(name);
            if (text.equals(raw)) continue;
            if (raw == null && !this.namespace.declares(name)) {
                this.notes.add("uniform " + name + " is not built into Avel; left in raw { } for mods that provide it");
                this.unknownUniforms.put(name, text);
                this.rawUniforms.add("uniform " + text);
                this.namespace.reserve(name);
            } else {
                this.notes.add("uniform " + name + " is not built into Avel and clashes with another declaration of " + name + "; it stays zero");
                stage.declareUnknownUniform(name, text);
            }
        }
    }

    private void appendDimensions(StringBuilder text) {
        for (Map.Entry<String, String> dimension : this.dimensions.entrySet()) {
            List<String> ids = this.properties.dimensions().get(dimension.getKey());
            if (ids == null) ids = List.of(VANILLA_DIMENSIONS.getOrDefault(dimension.getKey(), "*"));
            text.append("dimension ").append(dimension.getValue()).append(" = ").append(String.join(", ", ids.stream().map(id -> "\"" + id + "\"").toList())).append(";\n");
        }
        if (!this.dimensions.isEmpty()) text.append('\n');
    }

    private void appendExpressions(StringBuilder text) {
        for (AvelExpressionBinding variable : this.properties.variables()) {
            text.append("variable ").append(variable.type()).append(' ').append(variable.name()).append(" = ").append(variable.expression().strip()).append(";\n");
        }
        for (AvelExpressionBinding uniform : this.properties.customUniforms()) {
            text.append("uniform ").append(uniform.type()).append(' ').append(uniform.name()).append(" = ").append(uniform.expression().strip()).append(";\n");
        }
        if (!this.properties.variables().isEmpty() || !this.properties.customUniforms().isEmpty()) text.append('\n');
    }

    private void appendModules(StringBuilder text, Map<String, byte[]> files) {
        Map<String, StringBuilder> modules = new LinkedHashMap<>();
        for (Entry entry : this.namespace.order) {
            if (entry.isDefine()) {
                moduleText(modules, text, entry).append(guarded(entry.declaration.text() + "\n", entry.guard()));
            }
        }
        for (StringBuilder module : modules.values()) module.append('\n');
        text.append('\n');
        for (Entry entry : this.namespace.order) {
            if (!entry.isDefine()) {
                moduleText(modules, text, entry).append(guarded(entry.declaration.text() + "\n", entry.guard())).append('\n');
            }
        }
        for (Map.Entry<String, StringBuilder> module : modules.entrySet()) {
            text.append("import \"").append(module.getKey()).append("\";\n");
            files.put(module.getKey(), module.getValue().toString().getBytes(StandardCharsets.UTF_8));
        }
        if (!modules.isEmpty()) text.append('\n');
    }

    private static StringBuilder moduleText(Map<String, StringBuilder> modules, StringBuilder packText, Entry entry) {
        String file = entry.declaration.file();
        if (file == null) return packText;
        String base = file.substring(0, file.lastIndexOf('.'));
        String header = file.endsWith(".glsl") ? "// From shaders/" + file : "// The stages of program shaders/" + base;
        return modules.computeIfAbsent(MODULE_FOLDER + base + ".avsl", path -> new StringBuilder(header).append(".\n\n"));
    }

    private void appendTargets(StringBuilder text) {
        this.colorTargets.add(0);
        for (int index : this.colorTargets) appendColorTarget(text, index);
        for (int index : this.shadowTargets) {
            text.append("target scolor").append(index).append(" : ").append(targetFormat(setting("shadowcolor" + index + "Format", null, "RGBA8"))).append(" shadow");
            String clearColor = setting("shadowcolor" + index + "ClearColor", null, null);
            if (!this.constants.flag("shadowcolor" + index + "Clear", true)) {
                text.append(" keep");
            } else {
                text.append(" clear(").append(clearColor == null ? "1.0, 1.0, 1.0, 1.0" : clearComponents(clearColor)).append(')');
            }
            text.append(";\n");
        }
        text.append('\n');
    }

    private void appendColorTarget(StringBuilder text, int index) {
        List<String> legacyBuffers = AvslClassicProperties.LEGACY_BUFFERS;
        String legacy = index < legacyBuffers.size() ? legacyBuffers.get(index) : null;
        String format = targetFormat(setting("colortex" + index + "Format", legacy == null ? null : legacy + "Format", "RGBA8"));
        text.append("target ctex").append(index).append(" : ").append(format);
        String clearColor = setting("colortex" + index + "ClearColor", null, null);
        if (!this.constants.flag("colortex" + index + "Clear", true)) text.append(" keep");
        else if (clearColor != null) text.append(" clear(").append(clearComponents(clearColor)).append(')');
        else if (index != 0) text.append(index == 1 ? " clear(1.0, 1.0, 1.0, 1.0)" : " clear(0.0, 0.0, 0.0, 0.0)");
        for (TargetScale scale : this.classicProperties.targetScales(index)) {
            text.append(" scale(").append(scale.width()).append(", ").append(scale.height()).append(')');
            if (scale.when() != null) text.append(" when(").append(scale.when()).append(')');
        }
        List<String> size = this.classicProperties.targetSize(index);
        if (!size.isEmpty()) text.append(" size(").append(size.get(0)).append(", ").append(size.get(1)).append(')');
        text.append(";\n");
    }

    private static String targetFormat(String classic) {
        ChaosGpuTextureFormat format = AvelTextureFormats.parse(classic, null);
        return format == null ? classic : format.name();
    }

    private String setting(String name, String legacyName, String fallback) {
        String value = this.constants.raw(name);
        if (value == null && legacyName != null) value = this.constants.raw(legacyName);
        return value == null ? fallback : value.strip();
    }

    private static String clearComponents(String clearColor) {
        String text = clearColor.strip();
        int open = text.indexOf('(');
        int close = text.lastIndexOf(')');
        if (open >= 0 && close > open) text = text.substring(open + 1, close);
        String[] parts = text.split("\\s*,\\s*");
        List<String> components = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            components.add(AvslClassicOptions.optionValue("float", parts[Math.min(i, parts.length - 1)].strip()));
        }
        return String.join(", ", components);
    }

    private void appendSettings(StringBuilder text) {
        List<String> world = new ArrayList<>();
        for (String key : WORLD_SETTINGS) {
            String value = this.properties.flags().get(key);
            if (value != null) world.add(key + " = " + value.strip() + ";");
        }
        String sunPath = constantSetting("sunPathRotation");
        if (sunPath != null) world.add("sunPathRotation = " + sunPath + ";");
        appendSection(text, "world", world);
        if (this.shadowTargets.isEmpty() && !hasShadowPass() && !this.stagePack.isShadowHardwareFiltered()) return;
        List<String> shadow = new ArrayList<>();
        for (Map.Entry<String, String> setting : SHADOW_SETTINGS.entrySet()) {
            String value = CONSTANT_SETTINGS.contains(setting.getValue()) ? constantSetting(setting.getValue()) : this.properties.flags().get(setting.getValue());
            if (setting.getKey().equals("hardwareFiltering")) {
                value = this.stagePack.isShadowHardwareFiltered() ? "true" : null;
            }
            if (value != null) shadow.add(setting.getKey() + " = " + value.strip() + ";");
        }
        appendSection(text, "shadow", shadow);
    }

    private boolean hasShadowPass() {
        return this.passes.indexOf("pass shadow ") >= 0 || this.passes.indexOf("pass shadow.") >= 0;
    }

    private String constantSetting(String name) {
        if (this.options.contains(name)) return name;
        String code = this.codeConstants.get(name);
        if (code != null && this.options.contains(code.strip())) return code.strip();
        String value = this.constants.raw(name);
        if (value == null) return null;
        value = value.strip();
        if (AvslClassicOptions.NUMBER.matcher(value).matches()) {
            return AvslClassicOptions.optionValue(name.equals("shadowMapResolution") ? "int" : "float", value);
        }
        return value;
    }

    private static void appendSection(StringBuilder text, String section, List<String> lines) {
        if (lines.isEmpty()) return;
        text.append(section).append(" {\n");
        for (String line : lines) text.append("    ").append(line).append('\n');
        text.append("}\n\n");
    }

    private void copyDataFiles(Map<String, byte[]> files) throws IOException {
        for (String path : this.source.list("shaders")) {
            String relative = path.substring(SHADERS.length());
            String extension = relative.substring(relative.lastIndexOf('.') + 1);
            if (CODE_EXTENSIONS.contains(extension) || CONVERTED_FILES.contains(relative) || relative.equals("avel.json5")) {
                continue;
            }
            byte[] bytes = this.source.readBytes(path);
            if (bytes != null) files.put(relative, bytes);
        }
    }

    private String report() {
        StringBuilder report = new StringBuilder("# Conversion of ").append(this.source.name()).append("\n\n");
        report.append("Avel converted this pack from classic shaders to AvelSL: `pack.avsl` and a module under `avsl/` for each classic\n");
        report.append("file it included. Each classic `main` is a function named after its program, varyings and outputs are globals,\n");
        report.append("and the pass blocks copy them between stages and into targets. Options and their `#if` branches are kept; other\n");
        report.append("preprocessor branches are resolved for this Minecraft.\n\n");
        report.append("`colortexN` is target `ctexN` and `shadowcolorN` is `scolorN`. The vertex lightmap keeps classic 0..240 units.\n\n");
        if (this.notes.isEmpty()) report.append("Nothing needed a hand.\n");
        else appendNotes(report);
        return report.toString();
    }

    private void appendNotes(StringBuilder report) {
        report.append("## Needs a hand\n\n");
        Map<String, Set<String>> placesByMessage = new LinkedHashMap<>();
        for (String note : this.notes) {
            int split = note.indexOf(": ");
            String message = split < 0 ? note : note.substring(split + 2);
            Set<String> places = placesByMessage.computeIfAbsent(message, key -> new LinkedHashSet<>());
            if (split >= 0) places.add(note.substring(0, split));
        }
        for (Map.Entry<String, Set<String>> note : placesByMessage.entrySet()) {
            List<String> places = new ArrayList<>(note.getValue());
            report.append("- ").append(note.getKey());
            if (!places.isEmpty()) {
                report.append(" (").append(String.join(", ", places.subList(0, Math.min(places.size(), REPORTED_PLACES))));
                if (places.size() > REPORTED_PLACES) {
                    report.append(" and ").append(places.size() - REPORTED_PLACES).append(" more");
                }
                report.append(')');
            }
            report.append('\n');
        }
    }
}
