package dev.elifian.avel.common.shader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCapabilityException;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.CoreShader;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinkException;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.ResourceUse;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.Usage;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Takes the example pack from source to validated GLSL: every pass, layer and core shader block is linked as one program,
 * reflected and emitted for every target, and each stage is compiled and the GL stages linked by the reference compilers.
 * It runs once with default options and once with every specialized boolean option inverted, because a folded branch hides
 * the code inside it from the compilers.
 */
final class AvelShaderPackTest {
    private static final List<AvelShaderSession.ImplicitImport> HOST = List.of(new AvelShaderSession.ImplicitImport("@avel/prelude.avsl", null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel"));

    /**
     * Features above GLSL 3.30 each pass uses, by option variant; a target lacking one must refuse the pass and compile every
     * other. Lava edges mark blocks in a storage buffer and stay off in the inverted variant, as does the heat haze.
     */
    private static final Map<String, Set<AvelShaderFeature>> NEEDS = Map.of("default FULLSCREEN heat", Set.of(AvelShaderFeature.STORAGE_BUFFER), "default COMPUTE sparks", Set.of(AvelShaderFeature.COMPUTE, AvelShaderFeature.STORAGE_BUFFER), "default SCENE terrain", Set.of(AvelShaderFeature.STORAGE_BUFFER, AvelShaderFeature.VERTEX_STORES), "default COMPUTE clouds", Set.of(AvelShaderFeature.COMPUTE, AvelShaderFeature.IMAGE), "default SCENE shadow", Set.of(AvelShaderFeature.STORAGE_BUFFER, AvelShaderFeature.VERTEX_STORES), "inverted COMPUTE sparks", Set.of(AvelShaderFeature.COMPUTE, AvelShaderFeature.STORAGE_BUFFER), "inverted COMPUTE clouds", Set.of(AvelShaderFeature.COMPUTE, AvelShaderFeature.IMAGE));

    @TempDir
    Path directory;

    static AvelShaderSession.Result check() {
        AvelShaderSession.Result result = new AvelShaderSession(AvelShaderPackTest::resource, HOST).check("pack.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        return result;
    }

    static String resource(String path) {
        if (path.equals(AvelHostPrelude.PATH)) return AvelTestPrelude.text();
        String name = switch (path) {
            case "@avel/avel.avsl" -> "/assets/avel/avelsl/avel.avsl";
            default -> "/avelsl/pack/" + path;
        };
        try (InputStream stream = AvelShaderPackTest.class.getResourceAsStream(name)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Every specialized boolean option set to the opposite of its default. */
    static AvelShaderSpecialization inverted(List<AvelShaderModule> modules) {
        Map<SymbolId, Literal> values = new HashMap<>();
        for (AvelShaderModule module : modules) {
            for (Option option : module.options()) {
                if (!option.isLive() && option.type().equals(AvelShaderType.BOOL)) values.put(option.id(), new Literal(AvelShaderType.BOOL, option.defaultValue().booleanValue() ? 0 : 1, option.defaultValue().location()));
            }
        }
        return new AvelShaderSpecialization(values, Set.of(), null);
    }

    /** The entries of every pass, layer and core shader block, by a label naming the block. */
    static Map<String, List<String>> programs(AvelShaderSession.Result result) {
        Map<String, List<String>> programs = new LinkedHashMap<>();
        for (AvelShaderSession.PlacedPass placed : result.pipeline()) programs.put(placed.pass().kind() + " " + placed.pass().name(), placed.pass().entries());
        for (AvelShaderSession.PlacedLayer placed : result.layers()) programs.put("LAYER " + placed.layer().name(), placed.layer().entries());
        for (AvelShaderModule module : result.modules().values()) {
            for (CoreShader shader : module.shaders()) programs.put("SHADER " + module.name(), shader.entries());
        }
        return programs;
    }

    @Test
    void everyPassCompilesOnEveryTargetWithDefaultAndInvertedOptions() throws IOException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are not on PATH");
        AvelShaderSession.Result result = check();
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        Map<String, AvelShaderSpecialization> variants = Map.of("default", AvelShaderSpecialization.DEFAULTS, "inverted", inverted(modules));
        List<Job> jobs = new ArrayList<>();
        Map<String, Set<AvelShaderFeature>> needs = new TreeMap<>();
        List<String> failures = new ArrayList<>();
        for (Map.Entry<String, AvelShaderSpecialization> variant : new TreeMap<>(variants).entrySet()) {
            for (Map.Entry<String, List<String>> block : programs(result).entrySet()) {
                String pass = block.getKey();
                List<AvelLinkedShader> program;
                try {
                    program = AvelShaderLinker.link(modules, block.getValue(), variant.getValue());
                } catch (AvelShaderLinkException exception) {
                    failures.add(variant.getKey() + " " + pass + ": " + exception.problems());
                    continue;
                }
                for (AvelShaderTarget target : AvelShaderTarget.values()) {
                    Set<AvelShaderFeature> used = EnumSet.noneOf(AvelShaderFeature.class);
                    for (AvelShaderReflection stage : AvelShaderReflector.reflect(program, target)) used.addAll(stage.features());
                    used.removeIf(AvelShaderTarget.GLSL_330::supports);
                    if (!used.isEmpty()) needs.computeIfAbsent(variant.getKey() + " " + pass, key -> EnumSet.noneOf(AvelShaderFeature.class)).addAll(used);
                    boolean isSupported = used.stream().allMatch(target::supports);
                    try {
                        List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS);
                        if (!isSupported) failures.add(variant.getKey() + " " + pass + " " + target + ": emitted although it needs " + used);
                        jobs.add(new Job(variant.getKey() + "/" + target + "/" + pass, target, emitted));
                    } catch (AvelShaderCapabilityException exception) {
                        if (isSupported) failures.add(variant.getKey() + " " + pass + " " + target + ": " + exception.getMessage());
                    }
                }
            }
        }
        jobs.parallelStream().map(this::validate).filter(failure -> failure != null).sequential().forEach(failures::add);
        assertEquals(List.of(), failures, () -> failures.size() + " failures:\n" + String.join("\n\n", failures));
        assertEquals(NEEDS, needs);
    }

    @Test
    void passesReportWhatTheyBindAndWrite() {
        AvelShaderSession.Result result = check();
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        Map<String, Set<String>> bound = new TreeMap<>();
        for (AvelShaderSession.PlacedPass placed : result.pipeline()) {
            if (!Set.of("terrain", "clouds", "fog", "reflections").contains(placed.pass().name())) continue;
            List<AvelLinkedShader> program = AvelShaderLinker.link(modules, placed.pass().entries(), AvelShaderSpecialization.DEFAULTS);
            Set<String> described = new TreeSet<>();
            for (ResourceUse use : AvelShaderReflector.uses(AvelShaderReflector.reflect(program, AvelShaderTarget.VULKAN_450))) {
                if (use.usage() != Usage.UNIFORM) described.add(use.id().name() + " " + use.view() + " " + use.usage() + " " + use.access());
            }
            bound.put(placed.pass().name(), described);
        }
        assertEquals(Set.of("cloudMap DECLARED IMAGE WRITE"), bound.get("clouds"));
        assertEquals(Set.of("cloudMap SAMPLED_IMAGE SAMPLED READ", "depthtex0 DECLARED SAMPLED READ", "sceneTex DECLARED COLOR_OUTPUT WRITE", "sceneTex DECLARED SAMPLED READ", "stormNoiseTex DECLARED SAMPLED READ", "weatherTex DECLARED SAMPLED READ"), bound.get("fog"));
        assertEquals(Set.of("glowTex DECLARED COLOR_OUTPUT WRITE", "gtexture DECLARED SAMPLED READ", "lavaShore DECLARED STORAGE READ_WRITE", "lavaStill DECLARED SAMPLED READ", "normalTex DECLARED COLOR_OUTPUT WRITE", "sceneTex DECLARED COLOR_OUTPUT WRITE", "surfaceTex DECLARED COLOR_OUTPUT WRITE"), bound.get("terrain"));
        assertTrue(bound.get("reflections").contains("historyTex PREVIOUS SAMPLED READ"), () -> bound.get("reflections").toString());
        assertTrue(bound.get("reflections").contains("historyTex DECLARED COLOR_OUTPUT WRITE"), () -> bound.get("reflections").toString());
    }

    private record Job(String name, AvelShaderTarget target, List<AvelEmittedShader> stages) {
    }

    private String validate(Job job) {
        try {
            Path folder = Files.createDirectories(this.directory.resolve(job.name().replaceAll("[^A-Za-z0-9_.-]", "_")));
            List<Path> files = new ArrayList<>();
            for (AvelEmittedShader stage : job.stages()) {
                Path file = AvelShaderCompilers.write(folder, "stage", stage);
                files.add(file);
                String error = AvelShaderCompilers.compile(file, job.target());
                if (error != null) return job.name() + " " + stage.reflection().entry() + ":\n" + error + AvelShaderCompilers.numbered(stage.text());
            }
            if (files.size() < 2) return null;
            String error = AvelShaderCompilers.link(files, job.target());
            return error == null ? null : job.name() + " link:\n" + error;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
