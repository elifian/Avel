package dev.elifian.avel.common.baseline;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.AvelTransformContext;
import dev.elifian.avel.common.glsl.transform.AvelTransformedProgram;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything the loader and the transformer decide for one pack on every baseline driver: loader output, program order and
 * fallbacks, directives, and the final GLSL of each program for each vertex layout the game draws it with. Stage text goes to a
 * {@link GlslStore} under its hash; the returned files hold hashes only.
 */
final class AvelBaselineCapture {
    interface GlslStore {
        void put(String hash, String text);
    }

    private record Plan(String layoutName, boolean isAlphaTested) {
        String key() {
            return this.layoutName + (this.isAlphaTested ? " alpha" : " opaque");
        }
    }

    private record Transformed(String stageHashes, String details) {
    }

    private static final List<AvelProgramKind.Group> EXECUTION_ORDER = List.of(AvelProgramKind.Group.SETUP, AvelProgramKind.Group.BEGIN, AvelProgramKind.Group.SHADOW, AvelProgramKind.Group.SHADOWCOMP, AvelProgramKind.Group.PREPARE, AvelProgramKind.Group.GBUFFERS, AvelProgramKind.Group.DEFERRED, AvelProgramKind.Group.COMPOSITE, AvelProgramKind.Group.FINAL);
    private static final Comparator<AvelProgramId> PROGRAM_ORDER = Comparator.<AvelProgramId>comparingInt(id -> EXECUTION_ORDER.indexOf(id.kind().group())).thenComparingInt(id -> id.kind().ordinal()).thenComparingInt(AvelProgramId::index).thenComparing(AvelProgramId::addonName, Comparator.nullsFirst(Comparator.naturalOrder()));
    private static final Map<String, Integer> PROFILE_RANKS = Map.of("potato", 0, "verylow", 0, "minimum", 0, "low", 1, "medium", 2, "default", 2, "high", 3, "ultra", 4, "extreme", 4, "max", 4);
    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("#version\\s+(\\d+)");
    private static final int COMPUTE_GLSL_VERSION = 430;
    private static final String ROOT_LABEL = "(root)";
    private static final String FULLSCREEN = "avel:FULLSCREEN";
    private static final String SODIUM = "sodium:0.8";
    private static final String BLOCK = "vanilla:Position_Color_UV0_UV2_Normal";
    private static final String ENTITY = "vanilla:Position_Color_UV0_UV1_UV2_Normal";
    private static final String PARTICLE = "vanilla:Position_UV0_Color_UV2";
    private static final String POSITION_COLOR = "vanilla:Position_Color";
    private static final String POSITION_TEX = "vanilla:Position_UV0";
    private static final String POSITION_TEX_COLOR = "vanilla:Position_UV0_Color";
    private static final String CHAOS_ENGINE = "chaoslib:engine";

    private AvelBaselineCapture() {
    }

    static Map<String, String> capture(Path packPath, GlslStore glsl) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        files.put(AvelBaselineFiles.SOURCE, "path=" + packPath + "\nsha256=" + AvelBaselineFiles.fileHash(packPath) + "\n");
        for (AvelBaselineDriver driver : AvelBaselineDriver.ALL) {
            List<String> profiles = captureVariant(driver.name() + "-default", packPath, driver, null, files, glsl);
            for (String profile : lowestAndHighest(profiles)) captureVariant(driver.name() + "-profile-" + profile.replaceAll("[^A-Za-z0-9._-]", "_"), packPath, driver, profile, files, glsl);
        }
        return files;
    }

    /** Lowest and highest by the usual tier names; packs with other names get the first and last in alphabetical order. */
    private static List<String> lowestAndHighest(List<String> profiles) {
        List<String> alphabetical = profiles.stream().sorted().toList();
        List<String> tiers = alphabetical.stream().filter(profile -> PROFILE_RANKS.containsKey(profile.toLowerCase(Locale.ROOT))).sorted(Comparator.comparingInt(profile -> PROFILE_RANKS.get(profile.toLowerCase(Locale.ROOT)))).toList();
        List<String> pool = tiers.size() >= 2 ? tiers : alphabetical;
        if (pool.size() < 2) return pool;
        return List.of(pool.get(0), pool.get(pool.size() - 1));
    }

    private static List<String> captureVariant(String variant, Path packPath, AvelBaselineDriver driver, String profile, Map<String, String> files, GlslStore glsl) {
        StringBuilder header = new StringBuilder();
        header.append("variant: ").append(variant).append('\n');
        header.append("driver: ").append(driver.vendor()).append(" / ").append(driver.renderer()).append(" / GL ").append(driver.glVersion()).append('\n');
        header.append("features: ").append(AvelBaselineDump.line(driver.features())).append('\n');
        header.append("macros: ").append(AvelBaselineDump.line(driver.macros())).append('\n');
        header.append("profile: ").append(profile == null ? "none" : profile).append('\n');
        AvelBaselineLoader.Loaded loaded;
        try {
            loaded = AvelBaselineLoader.load(packPath, driver, profile);
        } catch (Exception exception) {
            header.append("load: FAILED\n").append(failure(exception));
            files.put(variant + "/pack.txt", header.toString());
            files.put(variant + "/programs.txt", header + "no programs: the pack did not load\n");
            return List.of();
        }
        AvelPack pack = loaded.pack();
        header.append("load: ok\n");
        files.put(variant + "/pack.txt", header + packText(loaded));
        files.put(variant + "/programs.txt", header + programsText(loaded, driver, glsl));
        return List.copyOf(pack.properties().profiles().keySet());
    }

    private static String failure(Exception exception) {
        StringBuilder text = new StringBuilder();
        text.append(exception.getClass().getSimpleName()).append(": ").append(exception.getMessage()).append('\n');
        if (exception instanceof AvelPackException packException) {
            for (String problem : packException.problems()) text.append("problem: ").append(problem).append('\n');
        }
        return text.toString();
    }

    private static String packText(AvelBaselineLoader.Loaded loaded) {
        StringBuilder text = new StringBuilder();
        text.append("compat: ").append(AvelBaselineDump.line(loaded.compatOrigins())).append('\n');
        text.append("patched files: ").append(AvelBaselineDump.line(loaded.patchedFiles())).append('\n');
        text.append("gbuffer:\n").append(indent(AvelBaselineDump.text(loaded.gbuffer()))).append('\n');
        text.append("pack:\n").append(indent(AvelBaselineDump.text(loaded.pack(), "programs", "computeChains")));
        return text.toString();
    }

    private static String programsText(AvelBaselineLoader.Loaded loaded, AvelBaselineDriver driver, GlslStore glsl) {
        AvelPack pack = loaded.pack();
        AvelCustomUniforms customUniforms = new AvelCustomUniforms(pack.properties(), List.of());
        Transforms transforms = new Transforms(loaded, driver, customUniforms.declarations(), glsl);
        transforms.startAll(pack);
        StringBuilder text = new StringBuilder();
        text.append("chaos engine layout: ").append(AvelVertexLayouts.byName(CHAOS_ENGINE) == null ? "absent" : "present").append('\n');
        text.append("custom uniform declarations: ").append(AvelBaselineDump.line(customUniforms.declarations())).append('\n');
        text.append("custom uniform problems: ").append(AvelBaselineDump.line(customUniforms.problems())).append('\n');
        text.append("dimensions: ").append(AvelBaselineDump.line(pack.dimensions().stream().map(AvelBaselineCapture::label).toList())).append('\n');
        for (AvelDimension dimension : pack.dimensions()) {
            text.append("\n== dimension ").append(label(dimension)).append(" ==\n");
            appendResolution(text, pack, dimension);
            appendPrograms(text, pack, dimension, transforms);
            appendComputeChains(text, pack, dimension, transforms);
        }
        return text.toString();
    }

    private static void appendResolution(StringBuilder text, AvelPack pack, AvelDimension dimension) {
        text.append("resolution by kind (kind -> program that runs it):\n");
        for (AvelProgramKind kind : AvelProgramKind.values()) {
            AvelProgramSource resolved = pack.resolve(dimension, kind);
            text.append("  ").append(kind.fileName()).append(" -> ").append(resolved == null ? "-" : resolved.name()).append('\n');
        }
    }

    private static void appendPrograms(StringBuilder text, AvelPack pack, AvelDimension dimension, Transforms transforms) {
        Map<AvelProgramId, AvelProgramSource> own = pack.programs().getOrDefault(dimension, Map.of());
        TreeSet<AvelProgramId> ids = new TreeSet<>(PROGRAM_ORDER);
        ids.addAll(own.keySet());
        ids.addAll(pack.programs().getOrDefault(AvelDimension.ROOT, Map.of()).keySet());
        text.append("programs in execution order:\n");
        for (AvelProgramId id : ids) {
            AvelProgramSource source = pack.program(dimension, id);
            if (own.containsKey(id)) transforms.appendProgram(text, source, pack.passes());
            else text.append("program ").append(id).append(": inherited from ").append(ROOT_LABEL).append('\n');
        }
    }

    private static void appendComputeChains(StringBuilder text, AvelPack pack, AvelDimension dimension, Transforms transforms) {
        Map<AvelProgramId, AvelComputeChain> own = pack.computeChains().getOrDefault(dimension, Map.of());
        TreeSet<AvelProgramId> ids = new TreeSet<>(PROGRAM_ORDER);
        ids.addAll(own.keySet());
        ids.addAll(pack.computeChains().getOrDefault(AvelDimension.ROOT, Map.of()).keySet());
        text.append("compute chains:\n");
        for (AvelProgramId id : ids) {
            if (!own.containsKey(id)) {
                text.append("chain ").append(id).append(": inherited from ").append(ROOT_LABEL).append('\n');
                continue;
            }
            text.append("chain ").append(id).append('\n');
            for (AvelProgramSource stage : own.get(id).stages()) transforms.appendProgram(text, stage, pack.passes());
        }
    }

    private static String label(AvelDimension dimension) {
        return dimension.folder().isEmpty() ? ROOT_LABEL : dimension.folder();
    }

    private static String indent(String text) {
        return "  " + text.stripTrailing().replace("\n", "\n  ") + "\n";
    }

    /** Transforms every (program, layout, alpha test) once per variant, in parallel, and prints them in program order. */
    private static final class Transforms {
        private final AvelBaselineLoader.Loaded loaded;
        private final AvelBaselineDriver driver;
        private final Map<String, String> customUniforms;
        private final GlslStore glsl;
        private final Map<AvelProgramSource, Map<String, CompletableFuture<Transformed>>> started = new IdentityHashMap<>();

        Transforms(AvelBaselineLoader.Loaded loaded, AvelBaselineDriver driver, Map<String, String> customUniforms, GlslStore glsl) {
            this.loaded = loaded;
            this.driver = driver;
            this.customUniforms = customUniforms;
            this.glsl = glsl;
        }

        void startAll(AvelPack pack) {
            for (Map<AvelProgramId, AvelProgramSource> programs : pack.programs().values()) {
                for (AvelProgramSource source : programs.values()) startAll(source);
            }
            for (Map<AvelProgramId, AvelComputeChain> chains : pack.computeChains().values()) {
                for (AvelComputeChain chain : chains.values()) {
                    for (AvelProgramSource stage : chain.stages()) startAll(stage);
                }
            }
        }

        private void startAll(AvelProgramSource source) {
            if (source.isCompute() && !this.driver.hasComputeShaders()) return;
            for (Plan plan : plans(source, source.id().kind())) transformed(source, plan);
        }

        void appendProgram(StringBuilder text, AvelProgramSource source, AvelPassDirectives passes) {
            AvelProgramKind kind = source.id().kind();
            text.append("program ").append(source.name()).append(" kind=").append(kind).append(" index=").append(source.id().index()).append(" addon=").append(source.id().addonName()).append('\n');
            for (Map.Entry<AvelShaderStage, String> stage : new TreeMap<>(source.stages()).entrySet()) {
                text.append("  source ").append(stage.getKey()).append(' ').append(AvelBaselineFiles.textHash(stage.getValue())).append(" lines=").append(stage.getValue().split("\n", -1).length).append('\n');
            }
            text.append("  directives:\n").append(indent(AvelBaselineDump.text(source.directives())).replaceAll("(?m)^", "  "));
            text.append("  blend: ").append(AvelBaselineDump.line(passes.programBlend(source.name(), kind))).append('\n');
            text.append("  bufferBlends: ").append(AvelBaselineDump.line(passes.bufferBlends(source.name()))).append('\n');
            text.append("  flips: ").append(AvelBaselineDump.line(passes.flips(source.name()))).append('\n');
            text.append("  scale: ").append(AvelBaselineDump.line(passes.scale(source.name()))).append('\n');
            text.append("  indirectDispatch: ").append(AvelBaselineDump.line(passes.indirectDispatch(source.name()))).append('\n');
            if (source.isCompute() && !this.driver.hasComputeShaders()) {
                text.append("  skipped: this GPU has no compute shaders\n");
                return;
            }
            for (Plan plan : plans(source, kind)) {
                Transformed transformed = transformed(source, plan).join();
                text.append("  variant ").append(plan.key()).append('\n');
                text.append("    stages: ").append(transformed.stageHashes()).append('\n');
                text.append(transformed.details());
            }
        }

        private CompletableFuture<Transformed> transformed(AvelProgramSource source, Plan plan) {
            Map<String, CompletableFuture<Transformed>> bySource = this.started.computeIfAbsent(source, ignored -> new LinkedHashMap<>());
            return bySource.computeIfAbsent(plan.key(), ignored -> CompletableFuture.supplyAsync(() -> transform(source, plan)));
        }

        private Transformed transform(AvelProgramSource source, Plan plan) {
            AvelProgramKind kind = source.id().kind();
            AvelVertexLayout layout = plan.layoutName() == null ? null : AvelVertexLayouts.byName(plan.layoutName());
            int minimumVersion = layout == null ? COMPUTE_GLSL_VERSION : AvelGlslTransformer.graphicsGlslVersion(this.driver.maxGlslVersion());
            AvelTransformContext context = new AvelTransformContext(kind, layout, source.directives().drawBuffers(), this.customUniforms, List.of(), coreGlslVersion(source, minimumVersion), this.driver.maxGlslVersion(), Map.of(), this.loaded.gbuffer(), plan.isAlphaTested(), false, false);
            AvelTransformedProgram program;
            try {
                program = AvelGlslTransformer.transform(source, context);
            } catch (RuntimeException exception) {
                return new Transformed("FAILED", "    exception: " + exception + "\n");
            }
            StringBuilder stages = new StringBuilder();
            for (Map.Entry<AvelShaderStage, String> stage : program.stages().entrySet()) {
                String text = sortedDefineRuns(stage.getValue());
                String hash = AvelBaselineFiles.textHash(text);
                this.glsl.put(hash, text);
                if (stages.length() > 0) stages.append(' ');
                stages.append(stage.getKey()).append('=').append(hash);
            }
            String details = AvelBaselineDump.text(program, "stages").replaceAll("(?m)^", "    ");
            return new Transformed(stages.toString(), "    glsl: " + context.glslVersion() + "\n" + details);
        }
        /** The baseline was recorded while the lightmap defines had no fixed order, so every run of adjacent #define lines is compared sorted. */
        private static String sortedDefineRuns(String glsl) {
            StringBuilder text = new StringBuilder(glsl.length());
            List<String> run = new ArrayList<>();
            for (String line : glsl.split("\n", -1)) {
                if (line.startsWith("#define ")) {
                    run.add(line);
                    continue;
                }
                run.sort(null);
                for (String define : run) text.append(define).append('\n');
                run.clear();
                text.append(line).append('\n');
            }
            run.sort(null);
            for (String define : run) text.append(define).append('\n');
            return text.toString();
        }

        private static List<Plan> plans(AvelProgramSource source, AvelProgramKind kind) {
            if (source.isCompute()) return List.of(new Plan(null, false));
            List<Plan> plans = new ArrayList<>();
            if (kind.group().isFullscreen()) {
                plans.add(new Plan(FULLSCREEN, true));
                return plans;
            }
            boolean isTerrain = layoutNames(kind).contains(SODIUM);
            for (String layoutName : layoutNames(kind)) {
                if (AvelVertexLayouts.byName(layoutName) == null) continue;
                plans.add(new Plan(layoutName, true));
                if (isTerrain) plans.add(new Plan(layoutName, false));
            }
            return plans;
        }

        private static List<String> layoutNames(AvelProgramKind kind) {
            List<String> layouts = new ArrayList<>(switch (kind) {
                case GBUFFERS_TERRAIN, GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT_MIP, GBUFFERS_TERRAIN_CUTOUT, GBUFFERS_WATER, SHADOW, SHADOW_SOLID, SHADOW_CUTOUT, SHADOW_WATER -> List.of(SODIUM, BLOCK);
                case GBUFFERS_PARTICLES, GBUFFERS_PARTICLES_TRANSLUCENT -> List.of(PARTICLE);
                case GBUFFERS_BASIC, GBUFFERS_LINE, GBUFFERS_SKYBASIC -> List.of(POSITION_COLOR);
                case GBUFFERS_TEXTURED, GBUFFERS_TEXTURED_LIT, GBUFFERS_SKYTEXTURED, GBUFFERS_CLOUDS -> List.of(POSITION_TEX_COLOR, POSITION_TEX);
                default -> List.of(ENTITY, BLOCK);
            });
            layouts.add(CHAOS_ENGINE);
            return layouts;
        }

        private static String coreGlslVersion(AvelProgramSource source, int minimumVersion) {
            int version = minimumVersion;
            for (String stageSource : source.stages().values()) {
                Matcher matcher = VERSION_DIRECTIVE.matcher(stageSource);
                if (matcher.find()) version = Math.max(version, Integer.parseInt(matcher.group(1)));
            }
            return version + " core";
        }
    }
}
