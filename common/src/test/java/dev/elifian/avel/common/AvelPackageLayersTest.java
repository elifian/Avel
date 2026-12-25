package dev.elifian.avel.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * A package may import only packages of its own layer or a lower one. Imports are read from the source,
 * including the {@code //$$} lines that other Minecraft versions switch on, so every version is checked at once.
 */
final class AvelPackageLayersTest {
    private static final String ROOT_PACKAGE = "dev/elifian/avel/common";
    private static final String BASE = "dev.elifian.avel.common.";
    private static final Pattern IMPORT = Pattern.compile("^\\s*(?://\\$\\$\\s*)?import\\s+(?:static\\s+)?dev\\.elifian\\.avel\\.common\\.([\\w.]+);");
    private static final String ROOT = "(root)";
    private static final String MIXIN_ACCESS = "mixin.access";

    /** Lower layers come first. Mixin accessor interfaces (any {@code access} package below {@code mixin}) only expose vanilla and are imported by everyone. */
    private static final Map<String, Integer> LAYERS = Map.ofEntries(
            Map.entry(ROOT, 0), Map.entry("debug", 0), Map.entry(MIXIN_ACCESS, 0),
            Map.entry("config", 1), Map.entry("api", 1), Map.entry("profiler", 1),
            Map.entry("glsl", 2),
            Map.entry("pack", 3), Map.entry("shader", 3), Map.entry("graph", 3),
            Map.entry("runtime", 4),
            Map.entry("world", 5),
            Map.entry("compat", 6),
            Map.entry("mixin", 7), Map.entry("gui", 7),
            Map.entry("init", 8));

    /** Allowed import targets of the pure packages, as source paths; they do not follow the table above. */
    private static final Map<String, List<String>> PURE_IMPORTS = Map.of("graph", List.of("graph/"), "shader", List.of("shader/", "graph/", "glsl/layout/"));
    private static final Pattern PLATFORM_IMPORT = Pattern.compile("^\\s*(?://\\$\\$\\s*)?import\\s+(?:static\\s+)?(net\\.minecraft|com\\.mojang|org\\.lwjgl|dev\\.elifian\\.chaoslib)\\.");
    private static final String ENTRY_POINT_IMPORT = "runtime.AvelRuntimeManager";

    /** The API's entry point {@code AvelApi.get()} returns the runtime manager; an installable holder would be null for mods that initialise earlier and let any mod replace the API. */
    private static final String ENTRY_POINT_FILE = "api/AvelApi.java";

    @Test
    void importsFollowTheLayerOrder() throws IOException, URISyntaxException {
        Path sources = sourceRoot();
        List<Path> javaFiles;
        try (Stream<Path> files = Files.walk(sources)) {
            javaFiles = files.filter(path -> path.toString().endsWith(".java")).toList();
        }
        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles) {
            String relative = sources.relativize(file).toString().replace('\\', '/');
            violations.addAll(violationsIn(relative, Files.readAllLines(file)));
        }
        assertTrue(violations.isEmpty(), "Imports against the layer order:\n" + String.join("\n", violations));
    }

    @Test
    void reportsImportOfHigherLayerWithFileAndLine() {
        List<String> lines = List.of("package dev.elifian.avel.common.runtime.pass;", "", "import dev.elifian.avel.common.world.AvelFrustumCulling;");
        List<String> violations = violationsIn("runtime/pass/AvelFrame.java", lines);
        assertEquals(1, violations.size());
        assertTrue(violations.get(0).startsWith("runtime/pass/AvelFrame.java:3 "), violations.get(0));
    }

    @Test
    void readsImportLinesOfOtherVersions() {
        List<String> lines = List.of("//#if MC >= 26.3", "//$$ import dev.elifian.avel.common.gui.AvelPauseButton;", "//#endif");
        assertEquals(1, violationsIn("config/AvelConfig.java", lines).size());
    }

    @Test
    void mixinAccessorsAreBelowEveryLayerThatUsesThem() {
        String access = "import dev.elifian.avel.common.mixin.access.GameRendererAccessor;";
        assertTrue(violationsIn("runtime/AvelThing.java", List.of(access)).isEmpty());
        assertTrue(violationsIn("compat/sodium/AvelThing.java", List.of("import dev.elifian.avel.common.mixin.compat.sodium.access.RenderSectionManagerAccessor;")).isEmpty());
        assertEquals(1, violationsIn("mixin/access/GameRendererAccessor.java", List.of("import dev.elifian.avel.common.mixin.render.client.pipeline.GameRendererMixin;")).size());
    }

    @Test
    void rootClassesAreImportableFromEverywhere() {
        assertTrue(violationsIn("debug/AvelGlDebug.java", List.of("import dev.elifian.avel.common.AvelWorldPhase;")).isEmpty());
        assertEquals(1, violationsIn("config/AvelConfig.java", List.of("import dev.elifian.avel.common.runtime.AvelRuntimeManager;")).size());
    }


    @Test
    void graphIsPureAndShaderOnlyReadsGraphAndFrameLayout() {
        assertTrue(violationsIn("shader/host/AvelRenderStages.java", List.of("import dev.elifian.avel.common.graph.AvelPipeline;", "import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;")).isEmpty());
        assertEquals(1, violationsIn("shader/host/AvelRenderStages.java", List.of("import dev.elifian.avel.common.runtime.host.AvelWorld;")).size());
        assertEquals(1, violationsIn("graph/AvelPipeline.java", List.of("import dev.elifian.avel.common.shader.ir.AvelShaderIr;")).size());
        assertEquals(1, violationsIn("graph/AvelPipeline.java", List.of("//$$ import net.minecraft.client.Minecraft;")).size());
        assertEquals(1, violationsIn("shader/ir/AvelShaderIr.java", List.of("import org.lwjgl.opengl.GL33;")).size());
        assertEquals(1, violationsIn("glsl/AvelThing.java", List.of("import dev.elifian.avel.common.shader.ir.AvelShaderIr;")).size());
        assertTrue(violationsIn("pack/AvelThing.java", List.of("import dev.elifian.avel.common.graph.AvelPipeline;")).isEmpty());
    }

    private static List<String> violationsIn(String relativePath, List<String> lines) {
        String from = layerOf(relativePath);
        List<String> violations = new ArrayList<>();
        if (PURE_IMPORTS.containsKey(from)) return pureViolationsIn(relativePath, from, lines);
        for (int i = 0; i < lines.size(); i++) {
            Matcher matcher = IMPORT.matcher(lines.get(i));
            if (!matcher.find()) continue;
            String imported = matcher.group(1);
            String to = layerOf(imported.replace('.', '/') + ".java");
            if (layerIndex(to) <= layerIndex(from)) continue;
            if (relativePath.equals(ENTRY_POINT_FILE) && imported.equals(ENTRY_POINT_IMPORT)) continue;
            violations.add(relativePath + ":" + (i + 1) + " imports " + BASE + imported + ": " + from + " (layer " + layerIndex(from) + ") must not depend on " + to + " (layer " + layerIndex(to) + ")");
        }
        return violations;
    }

    private static List<String> pureViolationsIn(String relativePath, String from, List<String> lines) {
        List<String> violations = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (PLATFORM_IMPORT.matcher(line).find()) {
                violations.add(relativePath + ":" + (i + 1) + " imports a platform class: " + from + " is pure Java");
                continue;
            }
            Matcher matcher = IMPORT.matcher(line);
            if (!matcher.find()) continue;
            String target = matcher.group(1).replace('.', '/') + ".java";
            if (PURE_IMPORTS.get(from).stream().noneMatch(target::startsWith)) {
                violations.add(relativePath + ":" + (i + 1) + " imports " + BASE + matcher.group(1) + ": " + from + " may import only " + PURE_IMPORTS.get(from));
            }
        }
        return violations;
    }

    private static int layerIndex(String layer) {
        Integer index = LAYERS.get(layer);
        if (index == null) throw new AssertionError("Package " + layer + " has no layer; add it to AvelPackageLayersTest.LAYERS or UNLAYERED");
        return index;
    }

    /** The layer key of a path below the root package; classes directly in the root are {@value #ROOT}. */
    private static String layerOf(String relativePath) {
        String[] parts = relativePath.split("/");
        if (parts.length == 1 || Character.isUpperCase(parts[0].charAt(0))) return ROOT;
        if (parts[0].equals("mixin")) {
            for (int i = 1; i < parts.length - 1; i++) {
                if (parts[i].equals("access")) return MIXIN_ACCESS;
            }
        }
        return parts[0];
    }

    private static Path sourceRoot() throws URISyntaxException {
        Path directory = Path.of(AvelPackageLayersTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        for (; directory != null; directory = directory.getParent()) {
            Path sources = directory.resolve("common/src/main/java").resolve(ROOT_PACKAGE);
            if (Files.isDirectory(sources)) return sources;
        }
        throw new AssertionError("common/src/main/java not found above the test classes");
    }
}
