package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.shader.ir.AvelShaderIr;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderParser;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks a module and everything it imports, keeping the results between runs. A module is checked again only when its
 * source or the export hash of one of its imports changed, so editing a function body rechecks that module alone.
 * Not thread-safe: one session belongs to one compiling thread.
 */
public final class AvelShaderSession {
    /** Path prefix of the modules Avel ships itself, such as the prelude and the layout decodes. */
    public static final String HOST_NAMESPACE = "@avel/";

    /** Reads module sources by path; returns null for a missing module. */
    public interface Sources {
        String read(String path);
    }

    /**
     * A module every module imports without writing it, such as the host prelude ({@code alias} null, names unqualified)
     * or the avel library ({@code alias} {@code avel}). An implicit module itself sees only the implicit modules listed
     * before it.
     */
    public record ImplicitImport(String path, String alias) {
    }

    /** A frame pass of the pipeline and the module that declares it and holds its entries. */
    public record PlacedPass(String module, AvelShaderIr.Pass pass) {
    }

    /** A menu layer and the module that declares it and holds its entry. */
    public record PlacedLayer(String module, AvelShaderIr.Layer layer) {
    }

    /**
     * {@code modules} lists every reached module with its imports before it; {@code pipeline} the frame passes in frame
     * order and {@code layers} the menu layers in pack order, where an import puts the imported module's passes and layers at
     * its own position; {@code menu} the option menu joined from every module; {@code checked} the modules this run checked
     * rather than reused. {@code warnings} name what the pack can run with but likely does not mean, such as an option no
     * screen reaches.
     */
    public record Result(Map<String, AvelShaderModule> modules, Map<String, AvelShaderExports> exports, List<PlacedPass> pipeline, List<PlacedLayer> layers, AvelShaderIr.Menu menu, List<AvelShaderProblem> problems, List<AvelShaderProblem> warnings, Set<String> checked) {
        public boolean isClean() {
            return this.problems.isEmpty();
        }
    }

    private record Parsed(String source, AvelShaderSyntax.File syntax, List<AvelShaderProblem> problems) {
    }

    private record Checked(String source, List<String> importHashes, AvelShaderChecker.Result result) {
    }

    private static final class Run {
        private final Map<String, Checked> done = new LinkedHashMap<>();
        private final Deque<String> stack = new ArrayDeque<>();
        private final List<AvelShaderProblem> problems = new ArrayList<>();
        private final Set<String> checked = new LinkedHashSet<>();
    }

    private final Sources sources;
    private final List<ImplicitImport> implicitImports;
    private final Map<String, Parsed> parsed = new HashMap<>();
    private final Map<String, Checked> cache = new HashMap<>();

    public AvelShaderSession(Sources sources, List<ImplicitImport> implicitImports) {
        this.sources = sources;
        this.implicitImports = List.copyOf(implicitImports);
    }

    public Result check(String root) {
        Run run = new Run();
        this.load(root, new AvelShaderLocation(root, 1), run);
        List<AvelShaderProblem> problems = new ArrayList<>(run.problems);
        Map<String, AvelShaderModule> modules = new LinkedHashMap<>();
        Map<String, AvelShaderExports> exports = new LinkedHashMap<>();
        for (Map.Entry<String, Checked> entry : run.done.entrySet()) {
            problems.addAll(this.parsed.get(entry.getKey()).problems());
            problems.addAll(entry.getValue().result().problems());
            modules.put(entry.getKey(), entry.getValue().result().module());
            exports.put(entry.getKey(), entry.getValue().result().exports());
        }
        List<PlacedPass> pipeline = new ArrayList<>();
        List<PlacedLayer> layers = new ArrayList<>();
        this.place(root, run, new HashSet<>(), pipeline, layers, problems);
        if (!pipeline.isEmpty()) frameResult(root, modules, pipeline, problems);
        surfaceFields(modules, problems);
        computedUniforms(modules, problems);
        AvelShaderMaterials.check(modules, problems);
        AvelShaderDraws.check(modules, pipeline, problems);
        List<AvelShaderProblem> warnings = new ArrayList<>();
        AvelShaderIr.Menu menu = AvelShaderPackMenu.join(modules, layers, problems, warnings);
        return new Result(modules, exports, List.copyOf(pipeline), List.copyOf(layers), menu, List.copyOf(problems), List.copyOf(warnings), Set.copyOf(run.checked));
    }

    /*
     * The frame shows exactly one result: a target marked output, or the screen.color a pass writes. Several conditional
     * screen writers are left to the graph loader, which folds their conditions.
     */
    private static void frameResult(String root, Map<String, AvelShaderModule> modules, List<PlacedPass> pipeline, List<AvelShaderProblem> problems) {
        AvelShaderIr.Resource output = null;
        for (AvelShaderModule module : modules.values()) {
            for (AvelShaderIr.Resource resource : module.resources()) {
                if (!resource.isOutput()) continue;
                if (output != null) problems.add(new AvelShaderProblem(resource.location(), "target " + resource.id().name() + " is a second frame output; " + output.id().name() + " in " + output.id().module() + " already is"));
                else output = resource;
            }
        }
        boolean hasScreenWriter = false;
        for (PlacedPass placed : pipeline) {
            AvelShaderIr.Pass pass = placed.pass();
            if (!pass.writesScreen()) continue;
            hasScreenWriter = true;
            if (output != null && pass.condition() == null) problems.add(new AvelShaderProblem(pass.location(), "pass " + pass.name() + " writes screen.color, but target " + output.id().name() + " is already the frame output"));
        }
        if (output == null && !hasScreenWriter) problems.add(new AvelShaderProblem(new AvelShaderLocation(root, 1), "the frame has no result; mark a target output or write screen.color in a pass"));
    }

    /** A surface field lives in one target, and the pack's colour in one field of one target, whichever module declares it. */
    private static void surfaceFields(Map<String, AvelShaderModule> modules, List<AvelShaderProblem> problems) {
        Map<AvelShaderIr.SurfaceField, AvelShaderIr.Resource> holders = new EnumMap<>(AvelShaderIr.SurfaceField.class);
        AvelShaderIr.Resource colourHolder = null;
        AvelShaderIr.SurfaceField colourField = null;
        for (AvelShaderModule module : modules.values()) {
            for (AvelShaderIr.Resource target : module.resources()) {
                for (AvelShaderIr.SurfaceChannel channel : target.surface()) {
                    AvelShaderIr.SurfaceField field = channel.field();
                    AvelShaderIr.Resource holder = holders.putIfAbsent(field, target);
                    if (holder != null && holder != target) {
                        problems.add(new AvelShaderProblem(target.location(), "surface field " + field.keyword() + " of target " + target.id().name() + " is already stored by target " + holder.id().name() + " in " + holder.id().module()));
                        continue;
                    }
                    if (!field.isColour()) continue;
                    if (colourHolder == null) {
                        colourHolder = target;
                        colourField = field;
                    } else if (colourHolder != target) {
                        problems.add(new AvelShaderProblem(target.location(), "target " + target.id().name() + " holds the colour as " + field.keyword() + ", but target " + colourHolder.id().name() + " in " + colourHolder.id().module() + " already holds it as " + colourField.keyword()));
                    }
                }
            }
        }
    }

    /** The host computes a pack's uniforms by name for the whole pack, so a name has one owner. */
    private static void computedUniforms(Map<String, AvelShaderModule> modules, List<AvelShaderProblem> problems) {
        Map<String, AvelShaderIr.Resource> byName = new HashMap<>();
        for (AvelShaderModule module : modules.values()) {
            for (AvelShaderIr.Resource uniform : module.computedUniforms()) {
                String name = uniform.id().name();
                AvelShaderIr.Resource existing = byName.putIfAbsent(name, uniform);
                if (existing != null) problems.add(new AvelShaderProblem(uniform.location(), "uniform " + name + " is already declared in " + existing.id().module()));
                if (AvelFrameLayout.contains(name)) problems.add(new AvelShaderProblem(uniform.location(), "uniform " + name + " has the name of a uniform of Avel; rename it"));
            }
        }
    }

    /** Resolves an import path: {@code /x} from the pack root, anything else from the importing module's folder. */
    public static String resolve(String importer, String path) {
        String joined = path.startsWith("/") ? path.substring(1) : importer.substring(0, importer.lastIndexOf('/') + 1) + path;
        Deque<String> parts = new ArrayDeque<>();
        for (String part : joined.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                if (!parts.isEmpty()) parts.removeLast();
                continue;
            }
            parts.addLast(part);
        }
        return String.join("/", parts);
    }

    private Checked load(String path, AvelShaderLocation from, Run run) {
        Checked done = run.done.get(path);
        if (done != null) return done;
        if (run.stack.contains(path)) {
            List<String> cycle = new ArrayList<>(run.stack);
            Collections.reverse(cycle);
            cycle = new ArrayList<>(cycle.subList(cycle.indexOf(path), cycle.size()));
            cycle.add(path);
            run.problems.add(new AvelShaderProblem(from, "import cycle: " + String.join(" -> ", cycle)));
            return null;
        }
        String source = this.sources.read(path);
        if (source == null) {
            run.problems.add(new AvelShaderProblem(from, "cannot find module " + path));
            return null;
        }
        Parsed parsed = this.parsed.get(path);
        if (parsed == null || !parsed.source().equals(source)) {
            List<AvelShaderProblem> problems = new ArrayList<>();
            parsed = new Parsed(source, AvelShaderParser.parse(path, source, problems), List.copyOf(problems));
            this.parsed.put(path, parsed);
        }
        run.stack.push(path);
        List<AvelShaderChecker.Imported> imports = new ArrayList<>();
        List<String> importHashes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ImplicitImport implicit : this.implicitImports(path)) {
            Checked imported = this.load(implicit.path(), new AvelShaderLocation(path, 1), run);
            if (imported == null || !seen.add(implicit.path())) continue;
            imports.add(new AvelShaderChecker.Imported(imported.result().exports(), implicit.alias()));
            importHashes.add(imported.result().exports().hash());
        }
        for (AvelShaderSyntax.Declaration declaration : parsed.syntax().declarations()) {
            if (!(declaration instanceof AvelShaderSyntax.Import written)) continue;
            String target = resolve(path, written.path());
            Checked imported = this.load(target, written.location(), run);
            if (imported == null) continue;
            if (!seen.add(target)) {
                run.problems.add(new AvelShaderProblem(written.location(), target + " is already imported"));
                continue;
            }
            imports.add(new AvelShaderChecker.Imported(imported.result().exports(), written.alias()));
            importHashes.add(imported.result().exports().hash());
        }
        run.stack.pop();
        Checked cached = this.cache.get(path);
        if (cached == null || !cached.source().equals(source) || !cached.importHashes().equals(importHashes)) {
            String hash = AvelShaderExports.sha256(source + "\n" + String.join("\n", importHashes));
            cached = new Checked(source, List.copyOf(importHashes), AvelShaderChecker.check(parsed.syntax(), hash, imports));
            this.cache.put(path, cached);
            run.checked.add(path);
        }
        run.done.put(path, cached);
        return cached;
    }

    private List<ImplicitImport> implicitImports(String path) {
        for (int i = 0; i < this.implicitImports.size(); i++) {
            if (this.implicitImports.get(i).path().equals(path)) return this.implicitImports.subList(0, i);
        }
        return this.implicitImports;
    }

    private void place(String path, Run run, Set<String> visited, List<PlacedPass> pipeline, List<PlacedLayer> layers, List<AvelShaderProblem> problems) {
        if (!visited.add(path) || !run.done.containsKey(path)) return;
        for (ImplicitImport implicit : this.implicitImports(path)) this.place(implicit.path(), run, visited, pipeline, layers, problems);
        AvelShaderModule module = run.done.get(path).result().module();
        Deque<AvelShaderIr.Pass> passes = new ArrayDeque<>(module.passes());
        Deque<AvelShaderIr.Layer> moduleLayers = new ArrayDeque<>(module.layers());
        for (AvelShaderSyntax.Declaration declaration : this.parsed.get(path).syntax().declarations()) {
            if (declaration instanceof AvelShaderSyntax.Import written) {
                this.place(resolve(path, written.path()), run, visited, pipeline, layers, problems);
            } else if (declaration instanceof AvelShaderSyntax.Pass && !passes.isEmpty() && passes.peekFirst().location().equals(declaration.location())) {
                AvelShaderIr.Pass pass = passes.removeFirst();
                for (PlacedPass placed : pipeline) {
                    if (placed.pass().name().equals(pass.name())) problems.add(new AvelShaderProblem(pass.location(), "pass " + pass.name() + " is already declared in " + placed.module()));
                }
                pipeline.add(new PlacedPass(path, pass));
            } else if (declaration instanceof AvelShaderSyntax.Layer && !moduleLayers.isEmpty() && moduleLayers.peekFirst().location().equals(declaration.location())) {
                AvelShaderIr.Layer layer = moduleLayers.removeFirst();
                for (PlacedLayer placed : layers) {
                    if (placed.layer().name().equals(layer.name())) problems.add(new AvelShaderProblem(layer.location(), "layer " + layer.name() + " is already declared in " + placed.module()));
                }
                layers.add(new PlacedLayer(path, layer));
            }
        }
    }
}
