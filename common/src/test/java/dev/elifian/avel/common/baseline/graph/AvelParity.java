package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.baseline.AvelGraphBaselineBridge;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelIrisRuntimeFacts;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.runtime.texture.AvelImageDeclaration;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphSubDraw;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.runtime.program.AvelIrisFacts;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Runs today's frame and the compiled graph side by side for one pack and dimension and lists every difference. */
final class AvelParity {
    /** Whole numbers at 1920x1080 hide rounding; the odd window shows how each size policy rounds. */
    private record Window(int width, int height, float[] renderScales) {
    }

    private static final List<Window> WINDOWS = List.of(new Window(1920, 1080, new float[] {1.0f, 0.5f}), new Window(1707, 961, new float[] {1.0f, 0.67f}));

    /** One scenario per frame: first (setup, shadow redraw), cached shadow, normal, no shadow, jittered. */
    private record Scenario(String name, boolean isSetup, boolean drawsShadow, boolean redrawsShadow, boolean isJittered) {
    }

    private static final List<Scenario> SCENARIOS = List.of(new Scenario("first", true, true, true, false), new Scenario("cached-shadow", false, true, false, false), new Scenario("normal", false, true, true, false), new Scenario("no-shadow", false, false, false, false), new Scenario("jittered", false, true, true, true));

    record Result(List<String> differences, int events, int frames) {
        /** Differences counted by the kind in square brackets that starts each line. */
        Map<String, Integer> kinds() {
            Map<String, Integer> kinds = new TreeMap<>();
            for (String difference : this.differences) kinds.merge(difference.substring(1, difference.indexOf(']')), 1, Integer::sum);
            return kinds;
        }
    }

    private AvelParity() {
    }

    /** Recorded reference facts of a baseline pack: {@code run/iris-baseline/<pack>/frame/<profile>-<dimension>.txt}. */
    static Path referenceFile(Path baseline, Path packPath, String profile, AvelDimension dimension) {
        String dimensionName = dimension.folder().isEmpty() ? "default" : dimension.folder();
        return baseline.resolve(AvelGraphBaselineBridge.slug(packPath)).resolve(AvelGraphBaselineBridge.FRAME_FOLDER).resolve((profile == null ? "default" : "profile-" + profile) + "-" + dimensionName + ".txt");
    }

    static Result run(AvelPack pack, AvelGbufferLayout gbuffer, int maxGlslVersion, AvelDimension dimension, Path referenceFile) {
        return run(pack, gbuffer, maxGlslVersion, dimension, referenceFile, pipeline -> pipeline);
    }

    /** Same, with the imported pipeline changed before it is compiled; a harness that cannot see the change is broken. */
    static Result run(AvelPack pack, AvelGbufferLayout gbuffer, int maxGlslVersion, AvelDimension dimension, Path referenceFile, UnaryOperator<AvelGraphPipeline> mutation) {
        List<String> differences = new ArrayList<>();
        AvelIrisFacts facts = AvelStubExecutor.irisFacts(pack, gbuffer, maxGlslVersion);
        AvelReferenceFacts referenceFacts = AvelReferenceFacts.load(referenceFile);
        AvelFramePlan plan;
        AvelGraphPipeline pipeline;
        try {
            pipeline = mutation.apply(AvelIrisGraphImporter.importPack(pack, dimension, facts).pipeline());
            plan = AvelGraphCompiler.compile(pipeline, dimension.folder());
        } catch (RuntimeException exception) {
            differences.add("[compile] compile failed: " + exception);
            return new Result(differences, 0, 0);
        }
        subDraws(pack, dimension, referenceFacts, facts, pipeline, differences);
        Map<String, int[]> localSizes = localSizes(pack, dimension);
        int events = 0;
        int frames = 0;
        for (Window window : WINDOWS) for (float renderScale : window.renderScales()) {
            AvelFrameSizes sizes = AvelFrameSizes.of(window.width(), window.height(), renderScale, referenceFacts.shadowResolution());
            AvelTrace reference = new AvelTrace();
            AvelReferenceFrame referenceFrame = new AvelReferenceFrame(pack, dimension, referenceFacts, reference, sizes);
            AvelTrace actual = new AvelTrace();
            AvelPlanWalker walker = new AvelPlanWalker(plan, actual, sizes, localSizes);
            boolean hasShadow = referenceFrame.hasShadowPass();
            Function<String, Set<String>> explained = geometry -> explainedResources(pack, dimension, referenceFacts, geometry);
            for (Scenario scenario : SCENARIOS) {
                boolean drawsShadow = scenario.drawsShadow() && hasShadow;
                referenceFrame.frame(scenario.isSetup(), drawsShadow, scenario.redrawsShadow() && drawsShadow, scenario.isJittered());
                walker.frame(scenario.isSetup(), drawsShadow, scenario.redrawsShadow() && drawsShadow, scenario.isJittered(), byKey(reference.events(), Set.of()));
                String label = window.width() + "x" + window.height() + " scale " + renderScale + " frame " + scenario.name();
                events += reference.events().size();
                frames++;
                compare(label, reference.events(), actual.events(), differences, explained);
            }
            imageSizes(pack, sizes, walker, window.width() + " scale " + renderScale, differences);
            for (String problem : walker.barrierProblems()) differences.add("[barrier] " + window.width() + " scale " + renderScale + " barrier: " + problem);
        }
        for (String failure : facts.failures()) differences.add("[facts] program rejected by the transformer: " + failure);
        return new Result(differences, events, frames);
    }

    /** Sub-programs of a camera scene node against the program and blend today's runtime draws for each kind. */
    private static void subDraws(AvelPack pack, AvelDimension dimension, AvelReferenceFacts referenceFacts, AvelIrisRuntimeFacts facts, AvelGraphPipeline pipeline, List<String> differences) {
        AvelReferenceFrame reference = new AvelReferenceFrame(pack, dimension, referenceFacts, new AvelTrace(), AvelFrameSizes.of(1920, 1080, 1.0f, referenceFacts.shadowResolution()));
        for (AvelGraphNode node : pipeline.nodes()) {
            if (!(node.work() instanceof AvelGraphWork.SceneDraw draw) || !(pipeline.view(draw.view()) instanceof AvelGraphView.Camera)) continue;
            AvelGraphGeometry geometry = draw.filter().first();
            String own = reference.drawSignature(AvelReferenceFrame.kindsOf(geometry).get(0));
            Map<AvelGraphDrawKind, String> today = new EnumMap<>(AvelGraphDrawKind.class);
            for (AvelProgramKind kind : AvelIrisGraphImporter.subKinds(geometry)) {
                String signature = reference.drawSignature(AvelIrisGraphImporter.programKind(geometry, kind));
                if (signature != null && !sameProgram(signature, own)) today.put(AvelIrisGraphImporter.drawKind(kind), signature);
            }
            for (AvelGraphDrawKind kind : AvelGraphDrawKind.values()) {
                AvelGraphSubDraw subDraw = draw.subDraws().get(kind);
                String expected = today.get(kind);
                String actual = subDraw == null ? null : subDrawSignature(subDraw, facts, pack, dimension);
                if (expected == null && actual == null) continue;
                if (expected == null || !expected.equals(actual)) differences.add("[subdraw] " + node.id() + " " + kind + ": today " + expected + " graph " + actual);
            }
        }
    }

    private static boolean sameProgram(String signature, String other) {
        return other != null && signature.substring(0, signature.indexOf('|') < 0 ? signature.length() : signature.indexOf('|')).equals(other.substring(0, other.indexOf('|') < 0 ? other.length() : other.indexOf('|')));
    }

    private static String subDrawSignature(AvelGraphSubDraw subDraw, AvelIrisRuntimeFacts facts, AvelPack pack, AvelDimension dimension) {
        String program = subDraw.shader().program().substring(subDraw.shader().program().lastIndexOf('/') + 1);
        StringBuilder signature = new StringBuilder(program);
        AvelProgramSource source = null;
        for (AvelProgramKind kind : AvelProgramKind.values()) {
            AvelProgramSource candidate = pack.resolve(dimension, kind);
            if (candidate != null && candidate.name().equals(program)) {
                source = candidate;
                break;
            }
        }
        if (source == null) return signature.toString();
        for (int buffer : facts.drawBuffers(source)) signature.append('|').append(buffer).append('=').append(AvelPlanWalker.blend(subDraw.raster().blendFor(AvelIrisGraphImporter.colorTarget(buffer))));
        return signature.toString();
    }

    /** AvelImage truncates a render-relative size; a declared fixed size is taken as written. */
    private static void imageSizes(AvelPack pack, AvelFrameSizes sizes, AvelPlanWalker walker, String label, List<String> differences) {
        for (Map.Entry<String, String> entry : pack.properties().flags().entrySet()) {
            if (!entry.getKey().startsWith("image.")) continue;
            AvelImageDeclaration declaration;
            try {
                declaration = AvelImageDeclaration.parse(entry.getKey().substring("image.".length()), entry.getValue());
            } catch (IllegalArgumentException exception) {
                continue;
            }
            String today = declaration.followsRenderSize() ? Math.max(1, (int) (sizes.renderWidth() * declaration.widthScale())) + "x" + Math.max(1, (int) (sizes.renderHeight() * declaration.heightScale())) : declaration.width() + "x" + declaration.height();
            String graph = walker.pixelsOf(AvelIrisGraphImporter.image(declaration.name()));
            if (graph != null && !today.equals(graph)) differences.add("[image-size] " + label + " " + declaration.name() + ": today " + today + " graph " + graph);
        }
    }

    private static void compare(String label, List<AvelTrace.Event> expected, List<AvelTrace.Event> actual, List<String> differences, Function<String, Set<String>> explained) {
        Map<String, AvelTrace.Event> expectedByKey = byKey(expected, used(expected, actual));
        Map<String, AvelTrace.Event> actualByKey = byKey(actual, used(expected, actual));
        for (AvelTrace.Event event : expectedByKey.values()) {
            AvelTrace.Event other = actualByKey.get(event.key());
            if (other == null) {
                differences.add("[missing] " + label + " " + event.key() + ": missing in graph; today reads " + event.reads() + " writes " + event.writes());
                continue;
            }
            if (event.type().equals("SCENE")) {
                sceneFields(label, event, other, differences, explained.apply(event.name()));
            } else {
                field(label, event, "reads", event.reads(), other.reads(), differences);
                field(label, event, "attachments", event.attachments(), other.attachments(), differences);
                field(label, event, "writes", event.writes(), other.writes(), differences);
            }
            field(label, event, "detail", event.detail(), other.detail(), differences);
        }
        for (AvelTrace.Event event : actualByKey.values()) {
            if (!expectedByKey.containsKey(event.key())) differences.add("[extra] " + label + " " + event.key() + ": extra in graph; reads " + event.reads() + " writes " + event.writes());
        }
        List<String> expectedOrder = new ArrayList<>(expectedByKey.keySet());
        List<String> actualOrder = new ArrayList<>(actualByKey.keySet());
        expectedOrder.removeIf(key -> key.startsWith("CLEAR:"));
        actualOrder.removeIf(key -> key.startsWith("CLEAR:"));
        expectedOrder.retainAll(actualOrder);
        actualOrder.retainAll(expectedOrder);
        if (!expectedOrder.equals(actualOrder)) {
            int at = 0;
            while (expectedOrder.get(at).equals(actualOrder.get(at))) at++;
            differences.add("[order] " + label + " first divergence at " + at + ": today " + expectedOrder.subList(at, Math.min(expectedOrder.size(), at + 3)) + " graph " + actualOrder.subList(at, Math.min(actualOrder.size(), at + 3)));
        }
    }

    /**
     * A scene node is a union over the programs the host may pick, so the graph may touch more than one draw does. Every
     * access of today's draw must be there unchanged; each extra resource must come from a program of that geometry.
     */
    private static void sceneFields(String label, AvelTrace.Event today, AvelTrace.Event graph, List<String> differences, Set<String> explained) {
        scene(label, today, "reads", today.reads(), graph.reads(), differences, explained);
        scene(label, today, "attachments", today.attachments().stream().sorted().toList(), graph.attachments().stream().sorted().toList(), differences, explained);
        scene(label, today, "writes", today.writes(), graph.writes(), differences, explained);
    }

    private static void scene(String label, AvelTrace.Event event, String field, List<String> today, List<String> graph, List<String> differences, Set<String> explained) {
        Set<String> known = resources(today);
        List<String> same = graph.stream().filter(token -> known.contains(resource(token))).toList();
        if (!same.equals(today)) differences.add("[scene-" + field + "] " + label + " " + event.key() + ": today " + today + " graph (same resources) " + same);
        for (String token : graph) {
            if (!known.contains(resource(token)) && !explained.contains(resource(token))) differences.add("[scene-unexplained] " + label + " " + event.key() + " " + field + ": " + token + " is no program's access");
        }
    }

    static Set<String> resources(List<String> tokens) {
        Set<String> resources = new HashSet<>();
        for (String token : tokens) resources.add(resource(token));
        return resources;
    }

    private static String resource(String token) {
        int end = token.indexOf("<-");
        if (end < 0) end = token.indexOf('[');
        return end < 0 ? token : token.substring(0, end);
    }

    /** Resources the programs the importer unions for a geometry read or draw to. */
    private static Set<String> explainedResources(AvelPack pack, AvelDimension dimension, AvelReferenceFacts facts, String geometryName) {
        Set<String> resources = new HashSet<>();
        try {
            List<AvelProgramKind> kinds = new ArrayList<>();
            if (geometryName.startsWith("shadow:")) {
                for (AvelProgramKind kind : AvelProgramKind.values()) {
                    if (kind.isShadow()) kinds.add(kind);
                }
            } else {
                AvelGraphGeometry geometry = AvelGraphGeometry.valueOf(geometryName.substring("gbuffers:".length()).toUpperCase(Locale.ROOT));
                Method subKinds = AvelIrisGraphImporter.class.getDeclaredMethod("subKinds", AvelGraphGeometry.class);
                subKinds.setAccessible(true);
                kinds.addAll(AvelReferenceFrame.kindsOf(geometry));
                kinds.addAll((List<AvelProgramKind>) subKinds.invoke(null, geometry));
            }
            for (AvelProgramKind kind : kinds) {
                AvelProgramSource source = pack.resolve(dimension, kind);
                if (source == null || source.isCompute()) continue;
                for (int buffer : facts.drawBuffers(source)) resources.add(AvelIrisGraphImporter.colorTarget(buffer));
                for (AvelGraphAccess access : facts.reads(source, 0)) resources.add(access.resource());
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
        return resources;
    }

    private static void field(String label, AvelTrace.Event event, String field, Object expected, Object actual, List<String> differences) {
        if (!expected.equals(actual)) differences.add("[" + field + "] " + label + " " + event.key() + " " + field + ": today " + expected + " graph " + actual);
    }

    /** Resources some event of either model touches; a clear of an unused buffer is a frame-start formality. */
    private static Set<String> used(List<AvelTrace.Event> expected, List<AvelTrace.Event> actual) {
        Set<String> resources = new HashSet<>();
        for (List<AvelTrace.Event> events : List.of(expected, actual)) {
            for (AvelTrace.Event event : events) {
                if (event.type().equals("CLEAR")) continue;
                for (String token : event.reads()) resources.add(token.substring(0, token.indexOf("<-")));
                for (String token : event.writes()) resources.add(token.indexOf('[') < 0 ? token : token.substring(0, token.indexOf('[')));
            }
        }
        return resources;
    }

    static Map<String, AvelTrace.Event> byKey(List<AvelTrace.Event> events, Set<String> used) {
        Map<String, AvelTrace.Event> byKey = new LinkedHashMap<>();
        for (AvelTrace.Event event : events) {
            if (event.type().equals("CLEAR") && !used.contains(event.name())) continue;
            byKey.put(event.key(), event);
        }
        return byKey;
    }

    private static Map<String, int[]> localSizes(AvelPack pack, AvelDimension dimension) {
        Map<String, int[]> sizes = new HashMap<>();
        List<AvelProgramSource> sources = new ArrayList<>(pack.programs().getOrDefault(dimension, Map.of()).values());
        for (AvelComputeChain chain : pack.computeChains().getOrDefault(dimension, Map.of()).values()) sources.addAll(chain.stages());
        for (AvelProgramSource source : sources) sizes.put(AvelIrisGraphImporter.shader(source, "").program(), source.directives().localSize());
        return sizes;
    }
}
