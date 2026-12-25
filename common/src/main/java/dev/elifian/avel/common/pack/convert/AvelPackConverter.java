package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.directive.AvelBufferNames;
import dev.elifian.avel.common.glsl.directive.AvelProgramDirectives;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.transform.parse.AvelDirectiveScanner;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.AvelPackKey;
import dev.elifian.avel.common.pack.compat.AvelCompatSections;
import dev.elifian.avel.common.pack.compat.AvelInferredCompat;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.AlphaTest;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.Context;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.Helper;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.Input;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.Output;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.Shape;
import dev.elifian.avel.common.pack.convert.AvelProgramTranslator.Stage;
import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Token;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Arm;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Call;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.ChoiceItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Code;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declarator;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Define;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Item;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Macro;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Piece;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.VariableItem;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.load.include.AvelIncludePaths;
import dev.elifian.avel.common.pack.load.preprocess.AvelEnvironmentMacros;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.shader.check.AvelShaderMaterials;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.MaterialKind;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelShaderLinkException;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.check.AvelShaderTypes;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Converts an Iris or OptiFine shader pack into an AvelSL pack: one module per pass, shared functions in library
 * modules, options, resources and menu in their own modules. Programs the checker rejects are left out and reported.
 */
public final class AvelPackConverter {
    public enum Step { READING, PROGRAMS, MODULES, WRITING }

    public interface Progress {
        void update(Step step, int done, int total);
    }

    /**
     * {@code leftOut} names the programs the checker rejected, in frame order; {@code problems} name the file, line and
     * reason of each rejection; {@code missing} names the left-out programs the default options run, so the converted pack
     * draws differently from the original; {@code unprovided} lists the uniforms and textures Avel does not provide, which the
     * converted code reads as 0, folded away where that settles a condition.
     */
    public record Report(int programs, List<String> leftOut, List<String> missing, List<String> problems, List<String> notes, Set<String> unprovided) {
        public int converted() {
            return this.programs - this.leftOut.size();
        }
    }

    public record Conversion(Map<String, byte[]> files, Report report) {
    }

    public record Saved(Path folder, Report report) {
    }

    /** A translated program in one folder; {@code dispatches} are those of a compute stage and empty for the others. */
    private record Variant(String program, String folder, Output output, List<Dispatch> dispatches, List<String> problems) {
    }

    /** One group count of a compute stage under the option condition that picks it, as a pass attribute. */
    private record Dispatch(Expr condition, String attribute) {
    }

    private record Pass(String program, String name, String folder, AvelProgramKind kind, Expr condition, Output output, List<String> draws, String header) {
    }

    /**
     * The helpers of one name in a pass, shared by every pass that has the same text. {@code name} is unique in the
     * pack: the second and later text variants of a source name get a number.
     */
    private record Entity(int id, String name, String file, int line, String text, Set<Integer> dependencies, Set<String> passes, Set<String> references) {
    }

    /** Entities, their modules and the pass bodies under the final names; computed once so names hold across check rounds. */
    private record Layout(Map<Integer, Entity> entities, Map<Integer, String> moduleOf, Map<String, List<Integer>> passEntities, Map<String, String> bodies) {
    }

    private static final String SHADERS = "shaders/";
    private static final String REPORT = "CONVERSION.md";
    /** Marks a report of this converter; bump it when converted packs of the previous revision stop loading. */
    private static final String REVISION = "<!-- avel converter revision 5 -->";
    private static final String OPTIONS = "options.avsl";
    private static final String RESOURCES = "resources.avsl";
    private static final String MENU = "menu.avsl";
    private static final String PACK = "pack.avsl";
    private static final String MATERIALS = "materials.avsl";
    private static final String LIBRARY = "@avel/avel.avsl";
    private static final int CHECK_ROUNDS = 12;
    private static final int COLOR_TARGETS = 16;
    private static final int SHADOW_TARGETS = 8;
    private static final Pattern PROGRAM_FILE = Pattern.compile("(gbuffers_\\w+|dh_\\w+|shadow(?:_\\w+)?|(?:setup|begin|shadowcomp|prepare|deferred|composite)\\d*|final)(?:_[a-z](?=\\.csh))?\\.(vsh|fsh|gsh|csh|tcs|tes)");
    /** Iris dispatches {@code X.csh}, then {@code X_a.csh} to {@code X_z.csh}, before the fragment program {@code X}. */
    private static final List<String> COMPUTE_SUFFIXES = Stream.concat(Stream.of(""), IntStream.rangeClosed('a', 'z').mapToObj(letter -> "_" + (char) letter)).toList();
    private static final Pattern VERSION = Pattern.compile("(?m)^\\s*#\\s*version\\b(.*)$");
    private static final Pattern NUMERIC_DEFINE = Pattern.compile("(?m)^\\s*#define\\s+(\\w+)\\s+(-?[0-9.]+[fF]?)\\s*(?://.*)?$");
    private static final Pattern BIOME = Pattern.compile("\\bBIOME_[A-Z0-9_]+\\b");
    private static final Pattern DEFINED_BIOME = Pattern.compile("#define\\s+(BIOME_\\w+)");
    private static final Pattern HOST_DECLARATION = Pattern.compile("(?m)^(uniform|texture|const) (\\w+) (\\w+)");
    private static final Pattern TARGET = Pattern.compile("(colortex|shadowcolor)(\\d+)");
    private static final Set<String> CODE_EXTENSIONS = Set.of("vsh", "fsh", "gsh", "csh", "tcs", "tes", "glsl", "inc");
    private static final List<String> SKY_ELEMENTS = List.of("SKY", "SUN", "MOON", "STARS", "CLOUDS", "WEATHER");
    private static final List<AvelProgramKind.Group> FRAME_ORDER = List.of(AvelProgramKind.Group.SETUP, AvelProgramKind.Group.BEGIN, AvelProgramKind.Group.SHADOW, AvelProgramKind.Group.SHADOWCOMP, AvelProgramKind.Group.PREPARE, AvelProgramKind.Group.GBUFFERS, AvelProgramKind.Group.DEFERRED, AvelProgramKind.Group.COMPOSITE, AvelProgramKind.Group.FINAL);
    private static final Map<String, String> VANILLA_DIMENSIONS = Map.of("world0", "minecraft:overworld", "world-1", "minecraft:the_nether", "world1", "minecraft:the_end");
    /** Distant Horizons programs and the kinds they run as, the kinds AvelGeometryImpl registers them with for Iris packs. */
    private static final Map<String, AvelProgramKind> FAR_PROGRAM_KINDS = Map.of(AvelDistantHorizonsPrograms.TERRAIN, AvelProgramKind.GBUFFERS_TERRAIN, AvelDistantHorizonsPrograms.WATER, AvelProgramKind.GBUFFERS_WATER, AvelDistantHorizonsPrograms.SHADOW, AvelProgramKind.SHADOW_SOLID);
    private static final Map<String, String> VANILLA_DIMENSION_NAMES = Map.of("world0", "OVERWORLD", "world-1", "NETHER", "world1", "END");

    private final AvelPackSource source;
    private final AvelPack pack;
    private final Map<String, String> code = new TreeMap<>();
    private final Map<String, String> environment;
    private final List<String> notes = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private final String prelude;
    private final Map<String, AvelShaderType> host = new HashMap<>();
    private final Set<String> hostConstants = new HashSet<>();
    private final AvelPackSettings settings;
    private final Map<String, AvelShaderType> packGlobals = new HashMap<>();
    private final Map<String, AvelProgramTranslator.PackBuffer> buffers = new LinkedHashMap<>();
    private final Map<String, Set<String>> programs = new LinkedHashMap<>();
    private final Map<String, String> dimensionNames = new LinkedHashMap<>();
    private final Map<String, Variant> variants = new HashMap<>();
    /** Buffers each translated fullscreen program draws into, by folder and program. */
    private final Map<String, Set<Integer>> drawBuffers = new HashMap<>();
    private final Set<String> droppedResources = new HashSet<>();
    /** {@code BIOME_*} names the pack reads that the game converting it lacks. */
    private final Set<String> lackingBiomes = new HashSet<>();
    private final Set<String> biomelessUniforms = new HashSet<>();

    private AvelPackConverter(AvelPackSource source, AvelPack pack, Map<String, Integer> knownBiomes) throws IOException {
        this.source = source;
        this.pack = pack;
        for (String path : source.list("shaders")) {
            if (CODE_EXTENSIONS.contains(path.substring(path.lastIndexOf('.') + 1))) this.code.put(path, source.read(path));
        }
        Map<String, String> environment = new LinkedHashMap<>(AvelEnvironmentMacros.standardWithOverrides(Map.of(), AvelPackFeature.all()));
        // DISTANT_HORIZONS is decided when the converted pack compiles (AvelPackSettings.HOST_TOGGLES); the material ids hold either way.
        environment.putAll(AvelDistantHorizonsPrograms.MACROS);
        environment.keySet().removeAll(AvelPackSettings.HOST_TOGGLES);
        this.environment = environment;
        Map<String, String> numericMacros = new HashMap<>();
        Set<String> biomes = new TreeSet<>();
        Set<String> definedBiomes = new HashSet<>();
        String propertiesText = source.read(SHADERS + "shaders.properties");
        for (String text : this.code.values()) {
            Matcher define = NUMERIC_DEFINE.matcher(text);
            while (define.find()) numericMacros.putIfAbsent(define.group(1), define.group(2));
            Matcher biome = BIOME.matcher(text);
            while (biome.find()) biomes.add(biome.group());
            Matcher defined = DEFINED_BIOME.matcher(text);
            while (defined.find()) definedBiomes.add(defined.group(1));
        }
        if (propertiesText != null) {
            Matcher biome = BIOME.matcher(propertiesText);
            while (biome.find()) biomes.add(biome.group());
        }
        biomes.removeAll(definedBiomes);
        biomes.removeAll(pack.options().options().keySet());
        Map<String, Integer> biomeConstants = new LinkedHashMap<>();
        for (String biome : biomes) {
            if (knownBiomes.containsKey(biome)) biomeConstants.put(biome, knownBiomes.get(biome));
            else this.lackingBiomes.add(biome);
        }
        this.prelude = AvelHostPrelude.generate(false, SKY_ELEMENTS, biomeConstants, List.of());
        Matcher declaration = HOST_DECLARATION.matcher(this.prelude);
        while (declaration.find()) {
            AvelShaderType type = AvelShaderTypes.named(declaration.group(2));
            if (type != null) this.host.put(declaration.group(3), type);
            if (declaration.group(1).equals("const")) this.hostConstants.add(declaration.group(3));
        }
        Map<String, String> temporal = AvelInferredCompat.mapping(AvelPackKey.of(source.name()), pack, source).section(AvelCompatSections.TEMPORAL_UPSCALE);
        this.settings = new AvelPackSettings(pack, propertiesText, temporal == null ? Map.of() : temporal, environment, numericMacros, this.host.keySet(), this.notes);
    }

    /**
     * Converts the pack at {@code packPath} into {@code output}, replacing what the folder held.
     *
     * @param knownBiomes the {@code BIOME_*} constants of the running game with their ids
     */
    public static Saved convert(Path packPath, Path output, Map<String, Integer> knownBiomes, Progress progress) throws IOException, AvelPackException {
        Conversion conversion;
        try (AvelPackSource source = AvelPackLoader.open(packPath)) {
            conversion = convert(source, knownBiomes, progress);
        }
        if (Files.exists(output)) {
            try (Stream<Path> stale = Files.walk(output)) {
                for (Path path : stale.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        int written = 0;
        for (Map.Entry<String, byte[]> file : conversion.files().entrySet()) {
            progress.update(Step.WRITING, written++, conversion.files().size());
            Path target = output.resolve(file.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
        }
        return new Saved(output, conversion.report());
    }

    public static Conversion convert(AvelPackSource source, Map<String, Integer> knownBiomes, Progress progress) throws IOException, AvelPackException {
        progress.update(Step.READING, 0, 1);
        AvelPack pack = AvelPackLoader.load(source, Map.of(), Map.of(), null, AvelDistantHorizonsPrograms.MACROS, AvelPackFeature.all());
        if (pack.isNative()) throw new AvelPackException(source.name() + " is already an AvelSL pack", List.of());
        return new AvelPackConverter(source, pack, knownBiomes).run(progress);
    }

    /** The folder a conversion of {@code packPath} goes to: {@code "<pack> AVSL"}, or a numbered one when a folder of that name is not a conversion. */
    public static Path outputFolder(Path packPath) {
        String name = packPath.getFileName().toString().replaceFirst("(?i)\\.zip$", "") + " AVSL";
        Path output = packPath.resolveSibling(name);
        for (int copy = 2; Files.exists(output) && !Files.exists(output.resolve(REPORT)); copy++) output = packPath.resolveSibling(name + " " + copy);
        return output;
    }

    private Conversion run(Progress progress) throws IOException {
        this.findPrograms();
        this.declarePackGlobals();
        List<String> names = new ArrayList<>(this.programs.keySet());
        names.sort(Comparator.comparingInt(AvelPackConverter::frameRank).thenComparingInt(AvelPackConverter::programNumber).thenComparing(name -> name));
        List<Pass> passes = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            progress.update(Step.PROGRAMS, i, names.size());
            passes.addAll(this.passes(names.get(i)));
        }
        passes.sort(Comparator.comparingInt(AvelPackConverter::passRank).thenComparingInt(AvelPackConverter::hostOrder));
        progress.update(Step.MODULES, 0, 1);
        Map<String, String> modules = this.check(passes);
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (Map.Entry<String, String> module : modules.entrySet()) files.put(module.getKey(), module.getValue().getBytes(StandardCharsets.UTF_8));
        files.put("avel.json5", "{\n    format: 2,\n    source: \"pack.avsl\"\n}\n".getBytes(StandardCharsets.UTF_8));
        this.copyDataFiles(files);
        Set<String> converted = new HashSet<>();
        Set<String> unprovided = new TreeSet<>();
        for (Pass pass : passes) {
            converted.add(pass.program());
            unprovided.addAll(pass.output().unprovided());
        }
        List<String> leftOut = names.stream().filter(name -> this.programs.containsKey(name) && !converted.contains(name)).toList();
        List<String> missing = leftOut.stream().filter(name -> this.programs.get(name).stream().anyMatch(folder -> this.settings.holdsByDefault(this.settings.enabled(folder, name)))).toList();
        Report report = new Report(this.programs.size(), leftOut, missing, List.copyOf(this.problems), List.copyOf(this.notes), unprovided);
        files.put(REPORT, report(this.source.name(), report).getBytes(StandardCharsets.UTF_8));
        return new Conversion(files, report);
    }

    /* Programs and their dimension folders. */

    private void findPrograms() {
        Set<String> folders = new LinkedHashSet<>(VANILLA_DIMENSIONS.keySet());
        folders.addAll(this.pack.properties().dimensions().keySet());
        for (String path : this.source.list("shaders")) {
            String relative = path.substring(SHADERS.length());
            int slash = relative.lastIndexOf('/');
            String folder = slash < 0 ? "" : relative.substring(0, slash);
            Matcher program = PROGRAM_FILE.matcher(relative.substring(slash + 1));
            if (!program.matches() || !folder.isEmpty() && !folders.contains(folder)) continue;
            String name = program.group(1);
            if (kindOf(name) == null) {
                this.note(relative + ": " + name + " is not a program Avel draws; skipped");
                continue;
            }
            this.programs.computeIfAbsent(name, key -> new TreeSet<>()).add(folder);
            if (!folder.isEmpty()) this.dimensionNames.computeIfAbsent(folder, this::dimensionName);
        }
    }

    private void note(String note) {
        if (!this.notes.contains(note)) this.notes.add(note);
    }

    private String dimensionName(String folder) {
        String name = VANILLA_DIMENSION_NAMES.getOrDefault(folder, folder.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_"));
        return this.settings.isOption(name) || this.host.containsKey(name) ? "DIM_" + name : name;
    }

    private static AvelProgramKind kindOf(String program) {
        AvelProgramKind farKind = FAR_PROGRAM_KINDS.get(program);
        if (farKind != null) return farKind;
        try {
            AvelProgramId id = AvelProgramId.parse(program);
            return id.addonName() == null ? id.kind() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int frameRank(String program) {
        return FRAME_ORDER.indexOf(kindOf(program).group());
    }

    private static int programNumber(String program) {
        AvelProgramKind farKind = FAR_PROGRAM_KINDS.get(program);
        return (farKind != null ? AvelProgramId.of(farKind) : AvelProgramId.parse(program)).index();
    }

    /**
     * Custom uniforms that read a biome this game lacks, directly or through another such uniform. Iris drops them and
     * the shaders read 0, so they stay undeclared and the translator reads them as 0.
     */
    private void collectBiomelessUniforms() {
        Map<String, String> uniforms = this.settings.customUniforms();
        Set<String> biomeless = this.biomelessUniforms;
        Set<String> lacking = new HashSet<>(this.lackingBiomes);
        boolean isGrowing = !lacking.isEmpty();
        while (isGrowing) {
            isGrowing = false;
            for (Map.Entry<String, String> uniform : uniforms.entrySet()) {
                if (biomeless.contains(uniform.getKey())) continue;
                Set<String> words = new HashSet<>();
                AvelProgramTranslator.collectWords(uniform.getValue().substring(uniform.getValue().indexOf('=')), words);
                String missing = words.stream().filter(lacking::contains).findFirst().orElse(null);
                if (missing == null) continue;
                biomeless.add(uniform.getKey());
                lacking.add(uniform.getKey());
                this.notes.add("uniform " + uniform.getKey() + " reads " + missing + ", which this game lacks; it reads 0");
                isGrowing = true;
            }
        }
    }

    private void declarePackGlobals() {
        AvelShaderType sampler = AvelShaderTypes.named("sampler2D");
        for (int i = 0; i < COLOR_TARGETS; i++) this.packGlobals.put("colortex" + i, sampler);
        for (int i = 0; i < SHADOW_TARGETS; i++) this.packGlobals.put("shadowcolor" + i, sampler);
        for (AvelPackSettings.PackTexture texture : this.settings.textures()) this.packGlobals.put(texture.name(), texture.isVolume() ? AvelShaderTypes.named("sampler3D") : sampler);
        for (AvelPackSettings.PackImage image : this.settings.images()) this.packGlobals.put(image.name(), AvelShaderTypes.imageOf(image.format(), image.isVolume() ? Dimension.D3 : Dimension.D2));
        this.collectBiomelessUniforms();
        for (Map.Entry<String, String> uniform : this.settings.customUniformTypes().entrySet()) {
            AvelShaderType type = AvelShaderTypes.named(uniform.getValue());
            if (type != null && !this.biomelessUniforms.contains(uniform.getKey())) this.packGlobals.put(uniform.getKey(), type);
        }
        for (String option : this.settings.optionNames()) this.packGlobals.put(option, this.settings.optionType(option));
        for (String dimension : this.dimensionNames.values()) this.packGlobals.put(dimension, AvelShaderType.BOOL);
    }

    /* Passes. */

    /** The passes of one program: one per group of dimensions that run the same code over the same geometry. */
    private List<Pass> passes(String program) {
        List<String> contexts = new ArrayList<>();
        contexts.add("");
        contexts.addAll(this.dimensionNames.keySet());
        Map<String, List<String>> groups = new LinkedHashMap<>();
        Map<String, String> groupFolders = new HashMap<>();
        Map<String, List<String>> groupDraws = new HashMap<>();
        Set<String> present = new LinkedHashSet<>();
        AvelProgramKind kind = kindOf(program);
        boolean isDrawn = isFullscreen(kind);
        List<Pass> passes = new ArrayList<>();
        for (String suffix : COMPUTE_SUFFIXES) passes.addAll(this.computePasses(program, program + suffix, contexts));
        for (String context : contexts) {
            String folder = this.folderFor(context, program);
            if (folder == null) continue;
            if (this.isComputeOnly(program, folder)) {
                isDrawn = true;
                continue;
            }
            present.add(context);
            List<String> draws = isFullscreen(kind) ? List.of() : this.draws(context, program);
            if (!isFullscreen(kind) && draws.isEmpty()) continue;
            isDrawn = true;
            Variant variant = this.variant(program, folder);
            if (!variant.problems().isEmpty()) continue;
            String signature = variant.output().body() + variant.output().helpers() + draws + AvelSourcePrinter.expression(this.settings.enabled(folder, program));
            groups.computeIfAbsent(signature, key -> new ArrayList<>()).add(context);
            groupFolders.putIfAbsent(signature, folder);
            groupDraws.putIfAbsent(signature, draws);
        }
        int computeCount = passes.size();
        for (Map.Entry<String, List<String>> group : groups.entrySet()) {
            String folder = groupFolders.get(group.getKey());
            Expr enabled = this.settings.enabled(folder, program);
            if (enabled.equals(AvelSourcePreprocessor.FALSE)) {
                this.note("shaders.properties: " + program + " is disabled; left out");
                continue;
            }
            Expr condition = AvelSourcePreprocessor.and(enabled, this.dimensionCondition(group.getValue(), present));
            String name = passes.size() == computeCount ? program : program + "_" + this.contextSuffix(group.getValue().get(0));
            Output output = this.variant(program, folder).output();
            List<String> draws = groupDraws.get(group.getKey());
            passes.add(new Pass(program, name, folder, kind, condition, output, draws, this.header(name, program, folder, kind, condition, output, draws)));
        }
        if (!isDrawn) {
            this.note(program + ": Avel draws no geometry with this program; skipped");
            this.programs.remove(program);
        }
        return passes;
    }

    private String contextSuffix(String context) {
        return context.isEmpty() ? "other" : this.dimensionNames.get(context).toLowerCase(Locale.ROOT);
    }

    /** Whether the program has compute stages but no fragment shader in the folder, which is no problem: it only dispatches. */
    private boolean isComputeOnly(String program, String folder) {
        AvelDimension dimension = new AvelDimension(folder);
        return !this.code.containsKey(dimension.path(program + ".fsh")) && COMPUTE_SUFFIXES.stream().anyMatch(suffix -> this.code.containsKey(dimension.path(program + suffix + ".csh")));
    }

    /**
     * The passes of the compute stage {@code stem.csh}: one per group of dimensions that run the same code, times one per
     * option branch that gives it other group counts.
     */
    private List<Pass> computePasses(String program, String stem, List<String> contexts) {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        Map<String, Variant> groupVariants = new HashMap<>();
        Set<String> present = new LinkedHashSet<>();
        for (String context : contexts) {
            String folder = this.folderFor(context, program);
            if (folder == null || !this.code.containsKey(new AvelDimension(folder).path(stem + ".csh"))) continue;
            present.add(context);
            Variant variant = this.variants.computeIfAbsent(folder + "/" + stem + ".csh", key -> this.translateCompute(program, stem, folder));
            if (!variant.problems().isEmpty()) continue;
            String signature = variant.output().body() + variant.output().helpers() + variant.dispatches() + AvelSourcePrinter.expression(this.settings.enabled(folder, program));
            groups.computeIfAbsent(signature, key -> new ArrayList<>()).add(context);
            groupVariants.putIfAbsent(signature, variant);
        }
        List<Pass> passes = new ArrayList<>();
        AvelProgramKind kind = kindOf(program);
        for (Map.Entry<String, List<String>> group : groups.entrySet()) {
            Variant variant = groupVariants.get(group.getKey());
            Expr enabled = this.settings.enabled(variant.folder(), program);
            if (enabled.equals(AvelSourcePreprocessor.FALSE)) continue;
            Expr condition = AvelSourcePreprocessor.and(enabled, this.dimensionCondition(group.getValue(), present));
            String name = stem + "_compute" + (passes.isEmpty() ? "" : "_" + this.contextSuffix(group.getValue().get(0)));
            List<Dispatch> dispatches = variant.dispatches();
            for (int i = 0; i < dispatches.size(); i++) {
                Dispatch dispatch = dispatches.get(i);
                String passName = dispatches.size() == 1 ? name : name + "_" + (i + 1);
                Expr passCondition = AvelSourcePreprocessor.and(condition, dispatch.condition());
                StringBuilder header = new StringBuilder("pass ").append(passName);
                if (!passCondition.equals(AvelSourcePreprocessor.TRUE)) header.append(" when(").append(AvelSourcePrinter.expression(this.settings.truth(passCondition))).append(')');
                if (kind.group() == AvelProgramKind.Group.SETUP) header.append(" once");
                header.append(' ').append(dispatch.attribute()).append(" {\n");
                passes.add(new Pass(program, passName, variant.folder(), kind, passCondition, variant.output(), List.of(), header.toString()));
            }
        }
        return passes;
    }

    /**
     * Frame group a pass is declared in. A camera pass that starts drawing in the translucent segment goes after the deferred
     * passes, where Iris draws it: the graph runs a single-segment pass where it is declared, so declared among the other
     * gbuffers it would run before deferred and the deferred passes would paint over it.
     */
    private static int passRank(Pass pass) {
        if (pass.kind().group() == AvelProgramKind.Group.GBUFFERS && hostOrder(pass) >= AvelGraphAnchor.TRANSLUCENT.ordinal()) return FRAME_ORDER.indexOf(AvelProgramKind.Group.DEFERRED);
        return frameRank(pass.program());
    }

    /**
     * Where the host draws a scene pass among the others of its group, which the graph requires of the declaration order:
     * a camera pass by the earliest segment it draws in, a shadow pass after the opaque ones when it draws only
     * translucent terrain. Iris programs carry no order of their own.
     */
    private static int hostOrder(Pass pass) {
        List<AvelGraphGeometry> drawn = pass.draws().stream().map(draw -> AvelGraphGeometry.valueOf(draw.toUpperCase(Locale.ROOT))).toList();
        if (pass.kind().isShadow()) return !drawn.isEmpty() && drawn.stream().allMatch(AvelGraphGeometry::isTranslucent) ? 1 : 0;
        return drawn.stream().mapToInt(geometry -> geometry.anchor().ordinal()).min().orElse(0);
    }

    /** Iris runs shadowcomp like composite, over the shadow targets. */
    private static boolean isFullscreen(AvelProgramKind kind) {
        return kind.group().isFullscreen() || kind.group() == AvelProgramKind.Group.SHADOWCOMP;
    }

    private static boolean writesShadowTargets(AvelProgramKind kind) {
        return kind.isShadow() || kind.group() == AvelProgramKind.Group.SHADOWCOMP;
    }

    private String folderFor(String context, String program) {
        Set<String> folders = this.programs.get(program);
        if (folders == null) return null;
        if (folders.contains(context)) return context;
        return folders.contains("") ? "" : null;
    }

    private Expr dimensionCondition(List<String> contexts, Set<String> present) {
        if (contexts.containsAll(present) && contexts.contains("")) return AvelSourcePreprocessor.TRUE;
        Expr condition;
        if (contexts.contains("")) {
            condition = AvelSourcePreprocessor.TRUE;
            for (Map.Entry<String, String> dimension : this.dimensionNames.entrySet()) {
                if (!contexts.contains(dimension.getKey())) condition = AvelSourcePreprocessor.and(condition, AvelSourcePreprocessor.not(new Name(dimension.getValue())));
            }
        } else {
            condition = AvelSourcePreprocessor.FALSE;
            for (String context : contexts) condition = AvelSourcePreprocessor.or(condition, new Name(this.dimensionNames.get(context)));
        }
        return condition;
    }

    /** Geometry classes a scene program draws in a dimension. */
    private List<String> draws(String context, String program) {
        List<String> draws = new ArrayList<>();
        boolean isShadow = kindOf(program).isShadow();
        for (AvelGraphGeometry geometry : AvelGraphGeometry.values()) {
            if (program.equals(this.drawingProgram(context, geometry, isShadow))) draws.add(geometry.name().toLowerCase(Locale.ROOT));
        }
        return draws;
    }

    /**
     * The program that draws a geometry class in a dimension, or null: Iris's program fallbacks, and for the far classes only
     * the Distant Horizons program itself, without which the host draws that geometry as terrain.
     */
    private String drawingProgram(String context, AvelGraphGeometry geometry, boolean isShadow) {
        if (geometry.isFar()) {
            String program = farProgram(geometry, isShadow);
            return program != null && this.folderFor(context, program) != null ? program : null;
        }
        AvelProgramKind kind = isShadow ? shadowKind(geometry) : sceneKind(geometry);
        while (kind != null && this.folderFor(context, kind.fileName()) == null) kind = kind.fallback();
        return kind == null ? null : kind.fileName();
    }

    /* Mirrors AvelIrisGraphImporter.farProgram: dh_shadow casts only the opaque far class. */
    private static String farProgram(AvelGraphGeometry geometry, boolean isShadow) {
        if (isShadow) return geometry == AvelGraphGeometry.FAR_TERRAIN ? AvelDistantHorizonsPrograms.SHADOW : null;
        return geometry == AvelGraphGeometry.FAR_TERRAIN ? AvelDistantHorizonsPrograms.TERRAIN : AvelDistantHorizonsPrograms.WATER;
    }

    /* Mirrors AvelIrisGraphImporter, which decides the same classes for Iris packs at runtime. */
    private static AvelProgramKind shadowKind(AvelGraphGeometry geometry) {
        return switch (geometry) {
            case TERRAIN_SOLID -> AvelProgramKind.SHADOW_SOLID;
            case TERRAIN_CUTOUT_MIPPED, TERRAIN_CUTOUT -> AvelProgramKind.SHADOW_CUTOUT;
            case TERRAIN_TRANSLUCENT, TRIPWIRE -> AvelProgramKind.SHADOW_WATER;
            case ENTITIES, TRANSLUCENT_ENTITIES -> AvelProgramKind.SHADOW_ENTITIES;
            case LIGHTNING -> AvelProgramKind.SHADOW_LIGHTNING;
            case BLOCK_ENTITIES -> AvelProgramKind.SHADOW_BLOCK;
            case SKY, CELESTIAL, FAR_TERRAIN, LINES, BASIC, DESTROY_OVERLAY, OPAQUE_PARTICLES, EARLY_PARTICLES, HAND_SOLID, FAR_WATER, PARTICLES, CLOUDS, WEATHER, WORLD_BORDER, HAND_TRANSLUCENT -> null;
        };
    }

    private static AvelProgramKind sceneKind(AvelGraphGeometry geometry) {
        return switch (geometry) {
            case SKY -> AvelProgramKind.GBUFFERS_SKYBASIC;
            case CELESTIAL -> AvelProgramKind.GBUFFERS_SKYTEXTURED;
            case TERRAIN_SOLID -> AvelProgramKind.GBUFFERS_TERRAIN_SOLID;
            case TERRAIN_CUTOUT_MIPPED -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP;
            case TERRAIN_CUTOUT -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT;
            case ENTITIES -> AvelProgramKind.GBUFFERS_ENTITIES;
            case BLOCK_ENTITIES -> AvelProgramKind.GBUFFERS_BLOCK;
            case LINES -> AvelProgramKind.GBUFFERS_LINE;
            case BASIC -> AvelProgramKind.GBUFFERS_BASIC;
            case DESTROY_OVERLAY -> AvelProgramKind.GBUFFERS_DAMAGEDBLOCK;
            case OPAQUE_PARTICLES -> AvelProgramKind.GBUFFERS_PARTICLES;
            case EARLY_PARTICLES, PARTICLES -> AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT;
            case HAND_SOLID -> AvelProgramKind.GBUFFERS_HAND;
            case TERRAIN_TRANSLUCENT, TRIPWIRE -> AvelProgramKind.GBUFFERS_WATER;
            case TRANSLUCENT_ENTITIES -> AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case LIGHTNING -> AvelProgramKind.GBUFFERS_LIGHTNING;
            case CLOUDS -> AvelProgramKind.GBUFFERS_CLOUDS;
            case WEATHER -> AvelProgramKind.GBUFFERS_WEATHER;
            case WORLD_BORDER -> AvelProgramKind.GBUFFERS_TEXTURED;
            case HAND_TRANSLUCENT -> AvelProgramKind.GBUFFERS_HAND_WATER;
            case FAR_TERRAIN, FAR_WATER -> null;
        };
    }

    private Variant variant(String program, String folder) {
        return this.variants.computeIfAbsent(folder + "/" + program, key -> this.translate(program, folder));
    }

    private Variant translate(String program, String folder) {
        AvelDimension dimension = new AvelDimension(folder);
        AvelProgramKind kind = kindOf(program);
        List<String> failures = new ArrayList<>();
        String fragmentPath = dimension.path(program + ".fsh");
        String vertexPath = dimension.path(program + ".vsh");
        if (kind.group() == AvelProgramKind.Group.SETUP) failures.add(AvelIncludePaths.displayName(dimension.path(program)) + ": setup programs, which Iris runs once at load, are not converted");
        if (this.code.containsKey(dimension.path(program + ".gsh"))) failures.add(AvelIncludePaths.displayName(dimension.path(program + ".gsh")) + ": geometry shaders are not converted");
        if (!this.code.containsKey(fragmentPath)) failures.add(AvelIncludePaths.displayName(fragmentPath) + ": the program has no fragment shader");
        if (!failures.isEmpty()) return this.failed(program, folder, failures);
        Stage vertex = this.code.containsKey(vertexPath) ? this.stage(vertexPath, failures) : null;
        Stage fragment = this.stage(fragmentPath, failures);
        if (!failures.isEmpty()) return this.failed(program, folder, failures);
        Shape shape = isFullscreen(kind) ? Shape.FULLSCREEN : Shape.SCENE;
        Set<String> volumeSamplers = new HashSet<>();
        if (vertex != null) volumeSamplers(vertex.items(), volumeSamplers);
        volumeSamplers(fragment.items(), volumeSamplers);
        Map<String, String> renames = this.settings.textureRenames(textureStage(kind), volumeSamplers);
        renames.putAll(this.settings.uniformRenames());
        if (FAR_PROGRAM_KINDS.containsKey(program)) {
            // As AvelAddonPrograms.drawProjectionMember does for Iris packs: a far draw projects with the Distant Horizons projection.
            renames.put("dhProjection", "projectionMatrix");
            renames.put("dhProjectionInverse", "projectionMatrixInverse");
        }
        if (isFullscreen(kind)) {
            Set<Integer> drawn = this.drawnBefore(program, folder);
            renames.keySet().removeIf(sampler -> drawn.contains(AvelBufferNames.mipmapDirectiveBufferIndex(sampler)));
            this.drawBuffers.put(folder + "/" + program, drawBuffers(fragment));
        }
        Context context = new Context(this.host, this.hostConstants, this.packGlobals, renames, this.settings.constantOptions(), this.settings::holdsByDefault, this.settings.bufferSizes(), this.buffers);
        String targetPrefix = kind == AvelProgramKind.FINAL ? null : writesShadowTargets(kind) ? "shadowcolor" : "colortex";
        AlphaTest alphaTest = shape == Shape.SCENE ? this.alphaTest(program, this.code.get(fragmentPath)) : null;
        Output output = AvelProgramTranslator.translate(context, new Input(program, shape, vertex, fragment, targetPrefix, writesShadowTargets(kind) ? SHADOW_TARGETS : COLOR_TARGETS, alphaTest));
        for (String note : output.notes()) this.note(note);
        if (!output.problems().isEmpty()) return this.failed(program, folder, output.problems());
        return new Variant(program, folder, output, List.of(), List.of());
    }

    /** The alpha test Iris adds to a scene program, which only a compatibility profile shader has; null for none. */
    private AlphaTest alphaTest(String program, String fragmentSource) {
        Matcher version = VERSION.matcher(fragmentSource);
        if (!AvelDirectiveScanner.isCompatibilityProfile(version.find() ? version.group(1) : "")) return null;
        AvelAlphaTest directive = AvelAlphaTest.directive(this.pack.properties().renderTargets(), program, this::note);
        if (directive == null) return AlphaTest.HOST;
        return directive.canDiscard() ? new AlphaTest(directive) : null;
    }

    private Variant translateCompute(String program, String stem, String folder) {
        AvelProgramKind kind = kindOf(program);
        List<String> failures = new ArrayList<>();
        Stage compute = this.stage(new AvelDimension(folder).path(stem + ".csh"), failures);
        if (!failures.isEmpty()) return this.failed(program, folder, failures);
        Set<String> volumeSamplers = new HashSet<>();
        volumeSamplers(compute.items(), volumeSamplers);
        Map<String, String> renames = this.settings.textureRenames(textureStage(kind), volumeSamplers);
        renames.putAll(this.settings.uniformRenames());
        Context context = new Context(this.host, this.hostConstants, this.packGlobals, renames, this.settings.constantOptions(), this.settings::holdsByDefault, this.settings.bufferSizes(), this.buffers);
        String targetPrefix = writesShadowTargets(kind) ? "shadowcolor" : "colortex";
        Output output = AvelProgramTranslator.translate(context, new Input(stem, Shape.COMPUTE, null, compute, targetPrefix, writesShadowTargets(kind) ? SHADOW_TARGETS : COLOR_TARGETS, null));
        for (String note : output.notes()) this.note(note);
        if (!output.problems().isEmpty()) return this.failed(program, folder, output.problems());
        if (this.pack.properties().raw().containsKey("indirect." + stem)) this.note("shaders.properties: indirect." + stem + " is not converted; the pass dispatches the counts of its workGroups");
        return new Variant(program, folder, output, this.dispatches(compute.items()), List.of());
    }

    /**
     * The group counts of a compute stage: its {@code const ivec3 workGroups} under each option branch that declares one,
     * else its {@code workGroupsRender} scale, else the render size, as Iris dispatches.
     */
    private List<Dispatch> dispatches(List<Item> items) {
        List<Dispatch> groups = new ArrayList<>();
        List<Dispatch> scales = new ArrayList<>();
        this.collectDispatches(items, AvelSourcePreprocessor.TRUE, groups, scales);
        if (!groups.isEmpty()) return groups;
        return scales.isEmpty() ? List.of(new Dispatch(AvelSourcePreprocessor.TRUE, "scale(1.0, 1.0)")) : scales;
    }

    private void collectDispatches(List<Item> items, Expr condition, List<Dispatch> groups, List<Dispatch> scales) {
        for (Item item : items) {
            if (item instanceof ChoiceItem choice) {
                Expr otherwise = condition;
                for (Arm<Item> arm : choice.arms()) {
                    Expr armCondition = arm.condition() == null ? otherwise : AvelSourcePreprocessor.and(otherwise, arm.condition());
                    if (!Boolean.FALSE.equals(this.settings.decided(armCondition, List.of()))) this.collectDispatches(arm.body(), armCondition, groups, scales);
                    if (arm.condition() != null) otherwise = AvelSourcePreprocessor.and(otherwise, AvelSourcePreprocessor.not(arm.condition()));
                }
            } else if (item instanceof VariableItem variable && variable.has("const") && variable.declarators().get(0).initializer() instanceof Call value) {
                List<String> counts = value.arguments().stream().map(AvelSourcePrinter::expression).toList();
                String name = variable.declarators().get(0).name();
                if (name.equals("workGroups")) groups.add(new Dispatch(condition, "groups(" + String.join(", ", counts) + ")"));
                else if (name.equals("workGroupsRender")) scales.add(new Dispatch(condition, "scale(" + String.join(", ", counts) + ")"));
            }
        }
    }

    /**
     * Buffers the earlier fullscreen programs of the texture stage draw into under any options. Iris stops handing out a
     * stage texture named after a color buffer once a program of the stage drew into that buffer.
     */
    private Set<Integer> drawnBefore(String program, String folder) {
        String stage = textureStage(kindOf(program));
        Comparator<String> frameOrder = Comparator.comparingInt(AvelPackConverter::frameRank).thenComparingInt(AvelPackConverter::programNumber);
        Set<Integer> drawn = new HashSet<>();
        for (String earlier : this.programs.keySet()) {
            String earlierFolder = this.folderFor(folder, earlier);
            if (earlierFolder == null || !textureStage(kindOf(earlier)).equals(stage) || frameOrder.compare(earlier, program) >= 0) continue;
            drawn.addAll(this.drawBuffers.getOrDefault(earlierFolder + "/" + earlier, Set.of()));
        }
        return drawn;
    }

    /** Adds the names of the {@code sampler3D} uniforms {@code items} declare, inside option blocks too. */
    private static void volumeSamplers(List<Item> items, Set<String> names) {
        for (Item item : items) {
            if (item instanceof ChoiceItem choice) {
                for (Arm<Item> arm : choice.arms()) volumeSamplers(arm.body(), names);
            } else if (item instanceof VariableItem variable && variable.type().name().equals("sampler3D")) {
                for (Declarator declarator : variable.declarators()) names.add(declarator.name());
            }
        }
    }

    /** Iris draws into buffer 0 alone when a program names no buffers. */
    private static Set<Integer> drawBuffers(Stage fragment) {
        if (fragment.drawBuffers().isEmpty()) return Set.of(0);
        Set<Integer> buffers = new HashSet<>();
        for (AvelSourcePreprocessor.DrawBuffers directive : fragment.drawBuffers()) {
            for (int buffer : directive.buffers()) buffers.add(buffer);
        }
        return buffers;
    }

    private Variant failed(String program, String folder, List<String> failures) {
        for (String failure : failures) this.problems.add(failure + " (" + (folder.isEmpty() ? "" : folder + "/") + program + " left out)");
        return new Variant(program, folder, null, List.of(), failures);
    }

    private Stage stage(String path, List<String> failures) {
        AvelSourcePreprocessor preprocessor = new AvelSourcePreprocessor(this.code::get, this.environment, this.settings.preprocessorOptions(), AvelPackSettings.HOST_TOGGLES, this.host.keySet());
        AvelSourcePreprocessor.Result preprocessed = preprocessor.run(path);
        for (String problem : preprocessed.problems()) {
            if (problem.contains(" does not exist") || problem.contains(" includes itself")) failures.add(problem);
            else this.note(problem);
        }
        try {
            AvelSourceParser.Result parsed = AvelSourceParser.parse(reserveNames(preprocessed.pieces()), this.settings);
            for (String note : parsed.notes()) this.note(note);
            return new Stage(path, parsed.items(), preprocessed.drawBuffers());
        } catch (AvelSourceParser.Failure failure) {
            failures.add(failure.where() + failure.getMessage());
            return null;
        }
    }

    /**
     * Appends {@code _} to pack identifiers spelled like an AvelSL stage namespace. A pack varying named {@code position}
     * would otherwise shadow the clip position the vertex stage must write, and the pass would draw nothing.
     */
    private static List<Piece> reserveNames(List<Piece> pieces) {
        List<Piece> renamed = new ArrayList<>(pieces.size());
        for (Piece piece : pieces) {
            if (piece instanceof Code code) {
                renamed.add(new Code(reserveName(code.token())));
            } else if (piece instanceof Define define) {
                Macro macro = define.macro();
                List<Token> body = new ArrayList<>(macro.body().size());
                for (Token token : macro.body()) body.add(reserveName(token));
                List<String> parameters = macro.parameters() == null ? null : macro.parameters().stream().map(name -> AvelShaderStageBuiltins.NAMESPACES.contains(name) ? name + "_" : name).toList();
                renamed.add(new Define(new Macro(macro.name(), parameters, body, macro.file(), macro.line(), macro.comments())));
            } else {
                renamed.add(piece);
            }
        }
        return renamed;
    }

    private static Token reserveName(Token token) {
        return token.kind() == AvelSourceLexer.Kind.WORD && AvelShaderStageBuiltins.NAMESPACES.contains(token.text()) ? token.withText(token.text() + "_") : token;
    }

    private static String textureStage(AvelProgramKind kind) {
        return switch (kind.group()) {
            case GBUFFERS -> "gbuffers";
            case SHADOWCOMP -> "shadowcomp";
            case SHADOW -> "shadow";
            case PREPARE -> "prepare";
            case BEGIN -> "begin";
            case DEFERRED -> "deferred";
            case SETUP -> "setup";
            default -> "composite";
        };
    }

    private String header(String name, String program, String folder, AvelProgramKind kind, Expr condition, Output output, List<String> draws) {
        StringBuilder header = new StringBuilder("pass ").append(name);
        if (!condition.equals(AvelSourcePreprocessor.TRUE)) header.append(" when(").append(AvelSourcePrinter.expression(this.settings.truth(condition))).append(')');
        if (kind.isShadow()) header.append(" view(shadow)");
        if (!draws.isEmpty()) header.append(" draws(").append(String.join(", ", draws)).append(')');
        List<String> mipmaps = this.mipmaps(folder, program, kind);
        if (!mipmaps.isEmpty()) header.append(" mipmaps(").append(String.join(", ", mipmaps)).append(')');
        String scale = isFullscreen(kind) ? this.settings.scale(program) : null;
        if (scale != null) header.append(" scale(").append(scale).append(')');
        String blend = this.settings.blend(program, output.written());
        if (blend != null) header.append(" blend(").append(blend).append(')');
        return header.append(" {\n").toString();
    }

    /** The targets a program's {@code colortexNMipmapEnabled} asks mipmaps of; Iris builds them only for fullscreen programs. */
    private List<String> mipmaps(String folder, String program, AvelProgramKind kind) {
        if (!isFullscreen(kind)) return List.of();
        AvelProgramSource source = this.pack.program(new AvelDimension(folder), AvelProgramId.parse(program));
        AvelProgramDirectives directives = source == null ? null : source.directives();
        List<String> names = new ArrayList<>();
        if (directives != null && directives.mipmappedBuffers() != null) {
            for (int buffer : directives.mipmappedBuffers()) names.add("colortex" + buffer);
        }
        return names;
    }

    /* Modules. */

    /** Checks the modules of the passes, leaving out passes the checker rejects until the rest is clean. */
    private Map<String, String> check(List<Pass> passes) {
        Layout layout = this.layout(passes);
        Map<String, String> modules = Map.of();
        for (int round = 0; round < CHECK_ROUNDS; round++) {
            Map<String, Set<String>> users = new HashMap<>();
            Map<String, TreeMap<Integer, Integer>> entityLines = new HashMap<>();
            Map<Integer, String> resourceLines = new HashMap<>();
            modules = this.modules(passes, layout, users, entityLines, resourceLines);
            if (round == 0 && System.getenv("AVEL_CONVERT_DUMP") != null) dumpDebug(modules);
            Map<String, String> sources = new HashMap<>(modules);
            sources.put(AvelHostPrelude.PATH, this.prelude);
            sources.put(LIBRARY, library());
            AvelShaderSession session = new AvelShaderSession(sources::get, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null), new AvelShaderSession.ImplicitImport(LIBRARY, "avel")));
            AvelShaderSession.Result result = session.check(PACK);
            Set<String> rejected = new LinkedHashSet<>();
            if (result.isClean()) {
                this.link(result, rejected);
                if (rejected.isEmpty()) return modules;
                passes.removeIf(pass -> rejected.contains(pass.name()));
                continue;
            }
            boolean isStuck = true;
            for (AvelShaderProblem problem : result.problems()) {
                String file = problem.location().file().startsWith("/") ? problem.location().file().substring(1) : problem.location().file();
                String where = file + ":" + problem.location().line() + ": " + problem.message();
                Set<String> rejectedPasses = blamed(file, problem.location().line(), layout, users, entityLines);
                if (rejectedPasses != null) {
                    rejected.addAll(rejectedPasses);
                    this.problems.add(where + " (" + String.join(", ", rejectedPasses) + " left out)");
                    isStuck = false;
                } else if (file.equals(RESOURCES) && resourceLines.containsKey(problem.location().line())) {
                    String resource = resourceLines.get(problem.location().line());
                    this.droppedResources.add(resource);
                    this.problems.add(where + " (" + resource + " left out)");
                    isStuck = false;
                } else {
                    this.problems.add(where);
                }
            }
            if (isStuck) return modules;
            passes.removeIf(pass -> rejected.contains(pass.name()));
        }
        return modules;
    }

    /** Links every checked pass with default option values; a pass the linker rejects joins {@code rejected}. */
    private void link(AvelShaderSession.Result result, Set<String> rejected) {
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        for (AvelShaderSession.PlacedPass placed : result.pipeline()) {
            try {
                AvelShaderLinker.link(modules, placed.pass().entries(), AvelShaderSpecialization.DEFAULTS);
            } catch (AvelShaderLinkException exception) {
                rejected.add(placed.pass().name());
                for (AvelShaderProblem problem : exception.problems()) this.problems.add(problem.location().file() + ":" + problem.location().line() + ": " + problem.message() + " (" + placed.pass().name() + " left out)");
            }
        }
    }

    private static void dumpDebug(Map<String, String> modules) {
        try {
            for (Map.Entry<String, String> module : modules.entrySet()) {
                Path file = Path.of(System.getenv("AVEL_CONVERT_DUMP")).resolve(module.getKey());
                Files.createDirectories(file.getParent());
                Files.writeString(file, module.getValue());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String library() {
        try (InputStream stream = AvelPackConverter.class.getResourceAsStream("/assets/avel/avelsl/avel.avsl")) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The passes a problem at {@code line} of {@code file} breaks: the users of the entity there, else of the whole module. */
    private static Set<String> blamed(String file, int line, Layout layout, Map<String, Set<String>> users, Map<String, TreeMap<Integer, Integer>> entityLines) {
        Set<String> moduleUsers = users.get(file);
        TreeMap<Integer, Integer> lines = entityLines.get(file);
        Map.Entry<Integer, Integer> entity = lines == null ? null : lines.floorEntry(line);
        if (entity == null) return moduleUsers;
        Set<String> entityUsers = new LinkedHashSet<>(layout.entities().get(entity.getValue()).passes());
        entityUsers.retainAll(moduleUsers);
        return entityUsers;
    }

    /**
     * Groups the helpers of every pass by name into entities. A group calls its dependencies by their final names before
     * its own text is compared, so a caller of a renamed variant becomes a variant itself.
     */
    private Layout layout(List<Pass> passes) {
        Set<String> taken = new HashSet<>(this.host.keySet());
        taken.addAll(this.packGlobals.keySet());
        for (Pass pass : passes) {
            for (Helper helper : pass.output().helpers()) taken.add(helper.name());
        }
        Naming naming = new Naming(new HashMap<>(), new LinkedHashMap<>(), new HashMap<>(), taken);
        Map<String, List<Integer>> passEntities = new LinkedHashMap<>();
        Map<String, String> bodies = new HashMap<>();
        for (Pass pass : passes) {
            Map<String, List<Helper>> groups = new LinkedHashMap<>();
            for (Helper helper : pass.output().helpers()) groups.computeIfAbsent(helper.name(), key -> new ArrayList<>()).add(helper);
            Map<String, Integer> resolved = new LinkedHashMap<>();
            for (String name : groups.keySet()) this.entity(name, groups, resolved, new HashSet<>(), naming);
            Map<String, String> renames = new HashMap<>();
            for (Map.Entry<String, Integer> group : resolved.entrySet()) {
                Entity entity = naming.entities().get(group.getValue());
                entity.passes().add(pass.name());
                if (!entity.name().equals(group.getKey())) renames.put(group.getKey(), entity.name());
            }
            passEntities.put(pass.name(), List.copyOf(resolved.values()));
            bodies.put(pass.name(), AvelProgramTranslator.renameWords(pass.output().body(), renames));
        }
        return new Layout(naming.entities(), this.placeEntities(naming.entities(), passes), passEntities, bodies);
    }

    /** Entity ids by signature, the entities, the number of variants of each source name and every name in use. */
    private record Naming(Map<String, Integer> ids, Map<Integer, Entity> entities, Map<String, Integer> variants, Set<String> taken) {
    }

    private int entity(String name, Map<String, List<Helper>> groups, Map<String, Integer> resolved, Set<String> visiting, Naming naming) {
        Integer known = resolved.get(name);
        if (known != null) return known;
        visiting.add(name);
        List<Helper> group = groups.get(name);
        Set<String> words = new LinkedHashSet<>();
        for (Helper helper : group) words.addAll(helper.references());
        Set<Integer> dependencies = new TreeSet<>();
        Map<String, String> renames = new HashMap<>();
        for (String word : words) {
            if (!groups.containsKey(word) || visiting.contains(word)) continue;
            int dependency = this.entity(word, groups, resolved, visiting, naming);
            dependencies.add(dependency);
            String dependencyName = naming.entities().get(dependency).name();
            if (!dependencyName.equals(word)) renames.put(word, dependencyName);
        }
        visiting.remove(name);
        StringBuilder joined = new StringBuilder();
        for (Helper helper : group) {
            if (!joined.isEmpty()) joined.append('\n');
            joined.append(helper.text());
        }
        String text = AvelProgramTranslator.renameWords(joined.toString(), renames);
        String file = group.get(0).file();
        int id = naming.ids().computeIfAbsent(file + "\n" + name + "\n" + text, key -> naming.ids().size());
        if (!naming.entities().containsKey(id)) {
            String unique = name;
            int variant = naming.variants().merge(name, 1, Integer::sum);
            if (variant > 1) {
                while (!naming.taken().add(name + "_" + variant)) variant++;
                naming.variants().put(name, variant);
                unique = name + "_" + variant;
            }
            String renamed = AvelProgramTranslator.renameWords(text, unique.equals(name) ? Map.of() : Map.of(name, unique));
            Set<String> references = new HashSet<>();
            AvelProgramTranslator.collectWords(renamed, references);
            references.remove(unique);
            naming.entities().put(id, new Entity(id, unique, file, group.get(0).line(), renamed, dependencies, new LinkedHashSet<>(), references));
        }
        resolved.put(name, id);
        return id;
    }

    /**
     * The module of every entity: one library module per source file, except helpers of a program's own stage file that
     * only that pass uses, which stay in its module. Library modules that import each other merge.
     */
    private Map<Integer, String> placeEntities(Map<Integer, Entity> entities, List<Pass> passes) {
        Map<String, Pass> byName = new HashMap<>();
        for (Pass pass : passes) byName.put(pass.name(), pass);
        Map<String, String> libraryPaths = libraryPaths(entities.values().stream().map(Entity::file).collect(Collectors.toCollection(TreeSet::new)));
        Map<Integer, String> moduleOf = new HashMap<>();
        for (Entity entity : entities.values()) {
            Pass only = entity.passes().size() == 1 ? byName.get(entity.passes().iterator().next()) : null;
            boolean isOwn = only != null && entity.file().startsWith(new AvelDimension(only.folder()).path(only.program() + "."));
            moduleOf.put(entity.id(), isOwn ? passPath(only) : libraryPaths.get(entity.file()));
        }
        // A helper built on a pass's own helper serves that pass alone, so it joins the pass instead of importing it.
        for (boolean isMoved = true; isMoved; ) {
            isMoved = false;
            for (Entity entity : entities.values()) {
                String module = moduleOf.get(entity.id());
                if (module.startsWith("passes/")) continue;
                for (int dependency : entity.dependencies()) {
                    String dependencyModule = moduleOf.get(dependency);
                    if (dependencyModule.startsWith("passes/")) {
                        moduleOf.put(entity.id(), dependencyModule);
                        isMoved = true;
                        break;
                    }
                }
            }
        }
        Map<String, Set<String>> edges = new HashMap<>();
        for (Entity entity : entities.values()) {
            for (int dependency : entity.dependencies()) {
                String from = moduleOf.get(entity.id());
                String to = moduleOf.get(dependency);
                if (!from.equals(to)) edges.computeIfAbsent(from, key -> new HashSet<>()).add(to);
            }
        }
        Map<String, String> merged = new HashMap<>();
        for (String module : edges.keySet()) {
            for (String reached : reachable(module, edges)) {
                if (!reached.equals(module) && reachable(reached, edges).contains(module)) {
                    String first = module.compareTo(reached) < 0 ? module : reached;
                    merged.put(module.equals(first) ? reached : module, first);
                }
            }
        }
        if (merged.isEmpty()) return moduleOf;
        Map<Integer, String> mergedModules = new HashMap<>();
        for (Map.Entry<Integer, String> entry : moduleOf.entrySet()) {
            String module = entry.getValue();
            while (merged.containsKey(module)) module = merged.get(module);
            mergedModules.put(entry.getKey(), module);
        }
        return mergedModules;
    }

    /** {@code lib/<path>.avsl} for every source file; files that differ only in their extension keep it in the name. */
    private static Map<String, String> libraryPaths(Set<String> files) {
        Map<String, List<String>> byBase = new LinkedHashMap<>();
        for (String file : files) {
            String display = AvelIncludePaths.displayName(file);
            if (display.startsWith("lib/")) display = display.substring("lib/".length());
            int dot = display.lastIndexOf('.');
            byBase.computeIfAbsent(dot > display.lastIndexOf('/') ? display.substring(0, dot) : display, key -> new ArrayList<>()).add(file);
        }
        Map<String, String> paths = new HashMap<>();
        for (Map.Entry<String, List<String>> base : byBase.entrySet()) {
            for (String file : base.getValue()) {
                String suffix = base.getValue().size() == 1 ? "" : "_" + file.substring(file.lastIndexOf('.') + 1);
                paths.put(file, "lib/" + base.getKey() + suffix + ".avsl");
            }
        }
        return paths;
    }

    private static String passPath(Pass pass) {
        return "passes/" + pass.name() + ".avsl";
    }

    private static Set<String> reachable(String start, Map<String, Set<String>> edges) {
        Set<String> seen = new HashSet<>();
        List<String> pending = new ArrayList<>(List.of(start));
        while (!pending.isEmpty()) {
            for (String next : edges.getOrDefault(pending.remove(pending.size() - 1), Set.of())) {
                if (seen.add(next)) pending.add(next);
            }
        }
        return seen;
    }

    /**
     * Prints the modules of the passes still in. {@code users} receives the passes of every pass and library module and
     * {@code entityLines} the first line of every entity in a library module, so problems blame only the passes they break.
     */
    private Map<String, String> modules(List<Pass> passes, Layout layout, Map<String, Set<String>> users, Map<String, TreeMap<Integer, Integer>> entityLines, Map<Integer, String> resourceLines) {
        Set<Integer> alive = new TreeSet<>(Comparator.comparing((Integer id) -> layout.entities().get(id).line()).thenComparing(id -> id));
        for (Pass pass : passes) {
            alive.addAll(layout.passEntities().get(pass.name()));
            for (int id : layout.passEntities().get(pass.name())) {
                String module = layout.moduleOf().get(id);
                if (module.startsWith("lib/")) users.computeIfAbsent(module, key -> new LinkedHashSet<>()).add(pass.name());
            }
        }
        Set<String> references = new HashSet<>();
        Map<String, Set<String>> passWords = new HashMap<>();
        for (Pass pass : passes) {
            Set<String> words = new HashSet<>();
            AvelProgramTranslator.collectWords(layout.bodies().get(pass.name()), words);
            AvelProgramTranslator.collectWords(pass.header(), words);
            references.addAll(words);
            passWords.put(pass.name(), words);
        }
        for (int id : alive) references.addAll(layout.entities().get(id).references());
        Map<String, String> resources = this.resources(passes, references, resourceLines);
        // Code names a buffer by its members, which resources.avsl declares too.
        Set<String> resourceNames = new HashSet<>(resources.keySet());
        for (Map.Entry<String, AvelProgramTranslator.PackBuffer> buffer : this.buffers.entrySet()) {
            if (resources.containsKey(buffer.getKey())) resourceNames.addAll(buffer.getValue().members());
        }
        Map<String, List<Entity>> contents = new LinkedHashMap<>();
        Map<String, Set<String>> imports = new HashMap<>();
        Map<String, Set<String>> words = new HashMap<>();
        for (int id : alive) {
            Entity entity = layout.entities().get(id);
            String module = layout.moduleOf().get(id);
            contents.computeIfAbsent(module, key -> new ArrayList<>()).add(entity);
            words.computeIfAbsent(module, key -> new HashSet<>()).addAll(entity.references());
            for (int dependency : entity.dependencies()) {
                String other = layout.moduleOf().get(dependency);
                if (!other.equals(module)) imports.computeIfAbsent(module, key -> new TreeSet<>()).add(other);
            }
        }
        Map<String, String> modules = new LinkedHashMap<>();
        StringBuilder pack = new StringBuilder();
        String options = this.settings.optionsSource();
        if (!options.isEmpty()) {
            modules.put(OPTIONS, options);
            pack.append("import \"").append(OPTIONS).append("\";\n");
        }
        // Sizes picked by when(...) read options.
        StringBuilder resourcesText = new StringBuilder(options.isEmpty() ? "" : "import \"/" + OPTIONS + "\";\n");
        int line = options.isEmpty() ? 1 : 2;
        for (Map.Entry<String, String> resource : resources.entrySet()) {
            resourcesText.append(resource.getValue()).append('\n');
            resourceLines.put(line++, resource.getKey());
        }
        if (!resources.isEmpty()) {
            modules.put(RESOURCES, resourcesText.toString());
            pack.append("import \"").append(RESOURCES).append("\";\n");
        }
        String materials = this.materialsSource();
        if (!materials.isEmpty()) {
            modules.put(MATERIALS, materials);
            pack.append("import \"").append(MATERIALS).append("\";\n");
        }
        String menu = this.settings.menuSource(this.langFiles());
        if (!menu.isEmpty()) {
            modules.put(MENU, (options.isEmpty() ? "" : "import \"/" + OPTIONS + "\";\n\n") + menu);
            pack.append("import \"").append(MENU).append("\";\n");
        }
        pack.append('\n').append(this.settings.worldSettings(passes.stream().anyMatch(pass -> pass.kind().isShadow())));
        for (Map.Entry<String, List<Entity>> library : new TreeMap<>(contents).entrySet()) {
            String path = library.getKey();
            if (!path.startsWith("lib/")) continue;
            StringBuilder text = new StringBuilder(this.importLines(path, imports, words.get(path), resourceNames));
            TreeMap<Integer, Integer> lines = new TreeMap<>();
            int entityLine = lineCount(text) + 1;
            for (Entity entity : library.getValue()) {
                lines.put(entityLine, entity.id());
                entityLine += lineCount(entity.text()) + 1;
                text.append(entity.text()).append('\n');
            }
            modules.put(path, text.toString());
            entityLines.put(path, lines);
        }
        for (Pass pass : passes) {
            String path = passPath(pass);
            Set<String> passImports = imports.computeIfAbsent(path, key -> new TreeSet<>());
            for (int id : layout.passEntities().get(pass.name())) {
                String module = layout.moduleOf().get(id);
                if (!module.equals(path)) passImports.add(module);
            }
            StringBuilder local = new StringBuilder();
            for (Entity entity : contents.getOrDefault(path, List.of())) local.append(entity.text()).append('\n');
            Set<String> allWords = new HashSet<>(passWords.get(pass.name()));
            allWords.addAll(words.getOrDefault(path, Set.of()));
            String text = this.importLines(path, imports, allWords, resourceNames) + local + (local.length() > 0 ? "\n" : "") + pass.header() + layout.bodies().get(pass.name()) + "}\n";
            modules.put(path, text);
            users.put(path, Set.of(pass.name()));
            pack.append("import \"").append(path).append("\";\n");
        }
        modules.put(PACK, pack.toString());
        return modules;
    }

    private static int lineCount(CharSequence text) {
        int lines = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        return lines;
    }

    private String importLines(String module, Map<String, Set<String>> imports, Set<String> words, Set<String> resources) {
        Set<String> lines = new TreeSet<>(imports.getOrDefault(module, Set.of()));
        for (String word : words) {
            if (this.settings.isOption(word)) lines.add(OPTIONS);
            if (resources.contains(word)) lines.add(RESOURCES);
        }
        StringBuilder text = new StringBuilder();
        for (String path : lines) text.append("import \"/").append(path).append("\";\n");
        return text.length() > 0 ? text.append('\n').toString() : "";
    }

    /** Resource declarations by name, for the targets, textures, uniforms and dimensions the passes use. */
    private Map<String, String> resources(List<Pass> passes, Set<String> references, Map<Integer, String> resourceLines) {
        Map<String, String> resources = new LinkedHashMap<>();
        for (Map.Entry<String, String> dimension : this.dimensionNames.entrySet()) {
            if (!references.contains(dimension.getValue())) continue;
            List<String> ids = this.pack.properties().dimensions().get(dimension.getKey());
            if (ids == null) ids = List.of(VANILLA_DIMENSIONS.getOrDefault(dimension.getKey(), "*"));
            resources.put(dimension.getValue(), "dimension " + dimension.getValue() + " = " + String.join(", ", ids.stream().map(id -> "\"" + id + "\"").toList()) + ";");
        }
        Map<String, String> uniforms = this.settings.customUniforms();
        Set<String> wanted = new HashSet<>();
        List<String> pending = new ArrayList<>();
        for (String name : uniforms.keySet()) {
            if (references.contains(name)) pending.add(name);
        }
        while (!pending.isEmpty()) {
            String name = pending.remove(pending.size() - 1);
            if (!wanted.add(name)) continue;
            Set<String> words = new HashSet<>();
            AvelProgramTranslator.collectWords(uniforms.get(name).substring(uniforms.get(name).indexOf('=')), words);
            for (String word : words) {
                if (uniforms.containsKey(word)) pending.add(word);
            }
        }
        for (Map.Entry<String, String> uniform : uniforms.entrySet()) {
            if (wanted.contains(uniform.getKey()) && !this.biomelessUniforms.contains(uniform.getKey())) resources.put(uniform.getKey(), uniform.getValue());
        }
        for (AvelPackSettings.PackTexture texture : this.settings.textures()) {
            if (references.contains(texture.name())) resources.put(texture.name(), texture.declaration());
        }
        for (AvelPackSettings.PackImage image : this.settings.images()) {
            if (references.contains(image.name())) resources.put(image.name(), image.declaration());
        }
        for (Map.Entry<String, AvelProgramTranslator.PackBuffer> buffer : this.buffers.entrySet()) {
            if (buffer.getValue().members().stream().anyMatch(references::contains)) resources.put(buffer.getKey(), buffer.getValue().declaration());
        }
        Set<String> mipmapped = new HashSet<>();
        boolean hasFinal = false;
        for (Pass pass : passes) {
            mipmapped.addAll(this.mipmaps(pass.folder(), pass.program(), pass.kind()));
            hasFinal |= pass.kind() == AvelProgramKind.FINAL;
        }
        Set<String> targets = new TreeSet<>(Comparator.comparing((String name) -> name.startsWith("shadow")).thenComparingInt(name -> Integer.parseInt(name.replaceAll("\\D", ""))));
        for (String reference : references) {
            if (TARGET.matcher(reference).matches()) targets.add(reference);
        }
        if (!hasFinal) targets.add("colortex0");
        for (String target : targets) {
            Matcher name = TARGET.matcher(target);
            name.matches();
            boolean isShadow = name.group(1).equals("shadowcolor");
            resources.put(target, this.settings.targetDeclaration(target, Integer.parseInt(name.group(2)), isShadow, mipmapped.contains(target), !hasFinal && target.equals("colortex0")));
        }
        resources.keySet().removeAll(this.droppedResources);
        return resources;
    }

    /* Files. */

    /**
     * {@code block.properties}, {@code item.properties} and {@code entity.properties} as groups that keep the pack's numbers,
     * which its code compares in ranges. An id an earlier line already claims is left out: Avel, like Iris, gives it the first.
     */
    private String materialsSource() {
        StringBuilder text = new StringBuilder();
        AvelMaterials materials = this.pack.materials();
        this.materialGroups(text, MaterialKind.BLOCKS, materials.blocks());
        this.materialGroups(text, MaterialKind.ITEMS, materials.items());
        this.materialGroups(text, MaterialKind.ENTITIES, materials.entities());
        if (!materials.layers().isEmpty()) this.note("block.properties: render layer overrides (" + String.join(", ", materials.layers().keySet()) + ") are not converted; the blocks draw in their usual layer");
        return text.toString();
    }

    private void materialGroups(StringBuilder text, MaterialKind kind, Map<Integer, List<String>> groups) {
        String keyword = kind.name().toLowerCase(Locale.ROOT);
        String noun = switch (kind) {
            case BLOCKS -> "block";
            case ITEMS -> "item";
            case ENTITIES -> "entity";
        };
        String file = noun + ".properties";
        List<AvelShaderMaterials.Entry> claimed = new ArrayList<>();
        for (Map.Entry<Integer, List<String>> group : groups.entrySet()) {
            List<String> ids = new ArrayList<>();
            for (String token : group.getValue()) {
                String id = materialId(token);
                if (AvelShaderMaterials.problem(kind, id) != null) {
                    this.note(file + ": " + token + " of " + group.getKey() + " is not a game id Avel reads; left out");
                    continue;
                }
                AvelShaderMaterials.Entry entry = AvelShaderMaterials.parse(id);
                if (claimed.stream().anyMatch(earlier -> earlier.isTag() == entry.isTag() && earlier.name().equals(entry.name()) && AvelShaderMaterials.overlaps(earlier, entry))) continue;
                claimed.add(entry);
                ids.add(id);
            }
            if (ids.isEmpty()) continue;
            text.append(keyword).append(' ').append(noun.toUpperCase(Locale.ROOT)).append('_').append(group.getKey()).append('(');
            text.append(ids.stream().map(id -> '"' + id + '"').collect(Collectors.joining(", "))).append(") = ").append(group.getKey()).append(";\n");
        }
    }

    /** An Iris material token such as {@code %minecraft:logs:axis=x,z} or {@code oak_log:axis=y} as an AvelSL id. */
    private static String materialId(String token) {
        boolean isTag = token.startsWith("%");
        String[] parts = (isTag ? token.substring(1) : token).split(":");
        boolean hasNamespace = parts.length >= 2 && parts[1].indexOf('=') < 0;
        StringBuilder id = new StringBuilder(isTag ? "#" : "").append(hasNamespace ? parts[0] : "minecraft").append(':').append(hasNamespace ? parts[1] : parts[0]);
        List<String> filters = new ArrayList<>();
        for (int i = hasNamespace ? 2 : 1; i < parts.length; i++) filters.add(parts[i].replace(',', '|'));
        if (!filters.isEmpty()) id.append('[').append(String.join(",", filters)).append(']');
        return id.toString();
    }

    private Map<String, String> langFiles() {
        Map<String, String> langs = new TreeMap<>();
        for (String path : this.source.list("shaders/lang")) {
            if (!path.endsWith(".lang")) continue;
            try {
                langs.put(path.substring(path.lastIndexOf('/') + 1, path.length() - ".lang".length()), this.source.read(path));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return langs;
    }

    private void copyDataFiles(Map<String, byte[]> files) throws IOException {
        for (String path : this.source.list("shaders")) {
            String relative = path.substring(SHADERS.length());
            String extension = relative.substring(relative.lastIndexOf('.') + 1);
            if (CODE_EXTENSIONS.contains(extension) || extension.equals("properties") || extension.equals("lang") || relative.equals("avel.json5")) continue;
            byte[] bytes = this.source.readBytes(path);
            if (bytes != null) files.put(relative, bytes);
        }
    }

    /** Whether {@code folder} holds a conversion an older Avel made, which this one may no longer load. */
    public static boolean isOutdated(Path folder) {
        Path report = folder.resolve(REPORT);
        try {
            return Files.isRegularFile(report) && !Files.readString(report).contains(REVISION);
        } catch (IOException e) {
            return false;
        }
    }

    private static String report(String packName, Report report) {
        StringBuilder text = new StringBuilder(REVISION).append("\n# Conversion of ").append(packName).append("\n\n");
        if (!report.missing().isEmpty()) text.append("**The converted pack draws differently from the original: ").append(String.join(", ", report.missing())).append(" did not convert, and the default options run them.**\n\n");
        text.append("Avel converted ").append(report.converted()).append(" of ").append(report.programs()).append(" programs to AvelSL.\n");
        text.append("`pack.avsl` imports a module per pass under `passes/`; functions several passes share live under `lib/`.\n\n");
        if (!report.problems().isEmpty()) {
            text.append("## Left out\n\n");
            for (String problem : report.problems()) text.append("- ").append(problem).append('\n');
            text.append('\n');
        }
        if (!report.unprovided().isEmpty()) {
            text.append("## Uniforms and textures Avel does not provide\n\n");
            text.append("They read 0, as GL reads an unset uniform or an unbound texture; conditions this settles are folded away.\n\n");
            for (String uniform : report.unprovided()) text.append("- `").append(uniform).append("`\n");
            text.append('\n');
        }
        if (!report.notes().isEmpty()) {
            text.append("## Notes\n\n");
            for (String note : report.notes()) text.append("- ").append(note).append('\n');
        }
        return text.toString();
    }
}
