package dev.elifian.avel.common.runtime.post;

import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelModTarget;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.post.AvelPostBlend;
import dev.elifian.avel.common.api.post.AvelPostEffect;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphPosition;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSampler;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelIrisRuntimeFacts;
import dev.elifian.avel.common.pack.graph.AvelPassStages;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl.AppliedPostEffect;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl.ActiveModPass;
import dev.elifian.avel.common.runtime.effect.AvelBuiltinGraph;
import dev.elifian.avel.common.runtime.effect.AvelEffectProgram;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Mod passes of {@code AvelProgramControlImpl} as graph edits: inserted passes at the position of their pass
 * point in program order, replacements in place of the pass step, disabled steps switched off. The final pass keeps presenting: disabling it or replacing it with a screen, compute or callback pass
 * presents the scene color, and passes after it follow the built-in overlays.
 */
public final class AvelModPassEdits {
    public static final String NODE_PREFIX = "mod:";
    public static final String SHADER_PREFIX = "mod/";
    /** Mod edits apply over the built-ins; their order among themselves is the list order. */
    public static final int PRIORITY = 0;
    /** Owner of the disables; the program control keeps no owner per disabled program. */
    public static final String CONTROL_OWNER = "program_control";
    private static final String FINAL_PASS = "final";
    private static final String SCREEN_COPY_SUFFIX = ":screen";
    private static final Pattern SCREEN_COPY_SAMPLER = Pattern.compile("\\b" + AvelBuiltinGraph.SCREEN_COPY + "\\b");
    private static final String POST_BELOW_SUFFIX = ":below";
    private static final String POST_MIX_SUFFIX = ":mix";
    private static final String POST_ADD_SUFFIX = ":add";
    private static final String POST_MULTIPLY_SUFFIX = ":multiply";
    private static final AvelGraphCondition POST_FRAMES = new AvelGraphCondition.Not(new AvelGraphCondition.Flag(AvelBuiltinGraph.VIEW_FRAME));
    private static final AvelGraphBlend MIX_WITH_BELOW = postBlend(AvelGraphBlend.Factor.SRC_ALPHA, AvelGraphBlend.Factor.ONE_MINUS_SRC_ALPHA);
    private static final AvelGraphBlend ADD_EFFECT_TO_BELOW = postBlend(AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.SRC_ALPHA);
    private static final AvelGraphBlend MULTIPLY_EFFECT_BY_BELOW = postBlend(AvelGraphBlend.Factor.ZERO, AvelGraphBlend.Factor.SRC_COLOR);
    private static final AvelGraphBlend ADD_REMAINING_BELOW = postBlend(AvelGraphBlend.Factor.SRC_ALPHA, AvelGraphBlend.Factor.ONE);

    private final AvelGraphPipeline pipeline;
    private final AvelPassStages stages;
    private final AvelIrisRuntimeFacts facts;
    private final AvelDimension dimension;
    private final AvelBuiltinGraph.Overlay overlay;
    private final List<AvelGraphEdit> edits = new ArrayList<>();
    private final List<AvelEffectProgram> programs = new ArrayList<>();
    private final Map<String, Callback> callbacks = new LinkedHashMap<>();
    private final Map<String, Pattern> modTargets = new LinkedHashMap<>();
    private final Map<String, String> lastAfter = new HashMap<>();

    private AvelModPassEdits(AvelGraphPipeline pipeline, AvelPassStages stages, AvelIrisRuntimeFacts facts, AvelDimension dimension, AvelBuiltinGraph.Overlay overlay) {
        this.pipeline = pipeline;
        this.stages = stages;
        this.facts = facts;
        this.dimension = dimension;
        this.overlay = overlay;
    }

    /**
     * @param edits built-in edits of the final node come first, so they join the built-in overlay; the rest belong to the mods
     * @param callbacks callback passes by the effect id of their node, for {@code AvelGraphEffects.register}
     */
    public record Translation(List<AvelGraphEdit> edits, List<AvelEffectProgram> programs, Map<String, Callback> callbacks) {
        public Translation {
            edits = List.copyOf(edits);
            programs = List.copyOf(programs);
            callbacks = Map.copyOf(callbacks);
        }
    }

    /** A callback pass and the stage it runs in, which its context reports. */
    public record Callback(ActiveModPass active, AvelStage stage) {
    }

    /**
     * @param overlay built-in edits of the same pipeline; their edits precede the translation's in the edit list
     * @param postStack {@code AvelPostStackEffect.stack()}, whose weight and post chain effects the caller registers
     */
    public static Translation translate(AvelGraphPipeline pipeline, AvelPassStages stages, AvelIrisRuntimeFacts facts, AvelDimension dimension, AvelBuiltinGraph.Overlay overlay, Set<String> disabled, Map<String, ActiveModPass> replacements, Map<AvelPassPoint, List<ActiveModPass>> insertions, List<AppliedPostEffect> postStack) {
        AvelModPassEdits translator = new AvelModPassEdits(pipeline, stages, facts, dimension, overlay);
        for (ActiveModPass active : replacements.values()) translator.collectTargets(active.pass());
        for (List<ActiveModPass> passes : insertions.values()) {
            for (ActiveModPass active : passes) translator.collectTargets(active.pass());
        }
        for (AppliedPostEffect applied : postStack) {
            if (applied.effect().kind() != AvelPostEffect.Kind.SHADER) continue;
            for (AvelModPass pass : postPasses(applied.effect())) translator.collectTargets(pass);
        }
        ActiveModPass finalReplacement = disabled.contains(FINAL_PASS) ? null : replacements.get(FINAL_PASS);
        if (disabled.contains(FINAL_PASS) || finalReplacement != null) translator.replaceFinal(finalReplacement);
        for (String program : new TreeSet<>(disabled)) {
            if (!program.equals(FINAL_PASS)) translator.disable(program);
        }
        for (String program : new TreeSet<>(replacements.keySet())) {
            if (!program.equals(FINAL_PASS) && !disabled.contains(program)) translator.replace(program, replacements.get(program));
        }
        List<AvelPassPoint> points = new ArrayList<>(insertions.keySet());
        points.sort(Comparator.comparingInt((AvelPassPoint point) -> point.stage().ordinal()).thenComparingInt(stages::rank));
        for (AvelPassPoint point : points) translator.insert(point, insertions.get(point));
        translator.insertPostStack(postStack);
        return new Translation(translator.edits, translator.programs, translator.callbacks);
    }

    /** Stages compiled for a mod pass: the fragment of a fullscreen pass names its draw buffers. */
    public static Map<AvelShaderStage, String> shaderStages(AvelModPass pass) {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        if (pass.kind() == AvelModPass.Kind.COMPUTE) {
            stages.put(AvelShaderStage.COMPUTE, pass.source());
            return stages;
        }
        stages.put(AvelShaderStage.VERTEX, pass.vertexSource());
        String fragment = pass.source();
        if (pass.kind() == AvelModPass.Kind.FULLSCREEN) {
            int[] drawBuffers = pass.targets().isEmpty() ? pass.drawBuffers() : IntStream.range(0, pass.targets().size()).toArray();
            fragment += renderTargetsDirective(drawBuffers);
        }
        stages.put(AvelShaderStage.FRAGMENT, fragment);
        return stages;
    }

    public static AvelProgramKind programKind(AvelModPass pass) {
        return pass.kind() == AvelModPass.Kind.SCREEN ? AvelProgramKind.FINAL : AvelProgramKind.COMPOSITE;
    }

    private static String renderTargetsDirective(int[] drawBuffers) {
        StringJoiner bufferList = new StringJoiner(",", "\n/* RENDERTARGETS: ", " */\n");
        for (int buffer : drawBuffers) bufferList.add(Integer.toString(buffer));
        return bufferList.toString();
    }

    /** The passes a shader effect runs, its own screen pass last. */
    private static List<AvelModPass> postPasses(AvelPostEffect effect) {
        List<AvelModPass> passes = new ArrayList<>(effect.passesBefore());
        passes.add(effect.shader());
        return passes;
    }

    /**
     * Effects of the post stack, in stack order before the {@code avel:post_stack} node, so after every mod pass of
     * the final stage.
     */
    private void insertPostStack(List<AppliedPostEffect> stack) {
        AvelGraphPosition next = new AvelGraphPosition.Node(AvelBuiltinGraph.POST_STACK, AvelGraphOperation.Placement.BEFORE);
        for (int index = 0; index < stack.size(); index++) {
            AppliedPostEffect applied = stack.get(index);
            List<AvelGraphResource> resources = new ArrayList<>(List.of(screenCopyResource()));
            if (applied.effect().kind() == AvelPostEffect.Kind.SHADER) {
                for (AvelModPass pass : postPasses(applied.effect())) resources.addAll(resources(pass));
            }
            List<AvelGraphNode> nodes = postNodes(index, applied);
            for (int i = 0; i < nodes.size(); i++) {
                AvelGraphNode node = nodes.get(i);
                this.edits.add(new AvelGraphEdit(applied.owner(), PRIORITY, new AvelGraphOperation.Insert(next, node.withCondition(postCondition(node)), i == 0 ? resources : List.of())));
                next = new AvelGraphPosition.Node(node.id(), AvelGraphOperation.Placement.AFTER);
            }
        }
    }

    /**
     * Nodes of one stack entry: the image below is copied when the effect samples it
     * or a blend draw needs it, the effect draws, then the weight node sets {@code avelPostWeight} for the blend draws.
     * The weight node writes nothing the graph sees, so its pin keeps it between the effect and the blends.
     */
    private List<AvelGraphNode> postNodes(int index, AppliedPostEffect applied) {
        AvelPostEffect effect = applied.effect();
        String id = AvelPostStackEffect.node(index);
        AvelGraphCondition partial = new AvelGraphCondition.Flag(AvelPostStackEffect.partialFlag(index));
        List<AvelGraphNode> nodes = new ArrayList<>();
        AvelGraphNode below = AvelGraphNode.of(id + POST_BELOW_SUFFIX, AvelGraphWork.COPY, AvelGraphAccess.of(AvelHostGraphIds.OUTPUT, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(AvelBuiltinGraph.SCREEN_COPY, AvelGraphUsage.COPY_TARGET));
        switch (effect.kind()) {
            case SHADER -> {
                nodes.add(below);
                for (AvelModPass pass : effect.passesBefore()) nodes.add(offscreenNode(pass));
                AvelModPass shader = effect.shader();
                AvelEffectProgram program = program(shader, List.of(AvelHostGraphIds.OUTPUT));
                List<AvelGraphAccess> accesses = new ArrayList<>(reads(program, AvelStage.FINAL));
                accesses.add(AvelGraphAccess.color(AvelHostGraphIds.OUTPUT));
                nodes.add(AvelGraphNode.of(id, fullscreen(shader)).withAccesses(accesses));
            }
            case POST_CHAIN -> {
                nodes.add(effect.blend() == AvelPostBlend.REPLACE ? below.withCondition(partial) : below);
                nodes.add(AvelGraphNode.of(id, new AvelGraphWork.External(id), AvelGraphAccess.color(AvelHostGraphIds.OUTPUT)).withPin(AvelBuiltinGraph.SIDE_EFFECT));
            }
        }
        String weight = AvelPostStackEffect.weightNode(index);
        nodes.add(AvelGraphNode.of(weight, new AvelGraphWork.External(weight)).withPin(AvelBuiltinGraph.SIDE_EFFECT));
        switch (effect.blend()) {
            case REPLACE -> nodes.add(postBlendNode(id + POST_MIX_SUFFIX, AvelBuiltinGraph.POST_BELOW_REMAINING_SHADER, MIX_WITH_BELOW).withCondition(partial));
            case ADD -> nodes.add(postBlendNode(id + POST_ADD_SUFFIX, AvelBuiltinGraph.POST_BELOW_WEIGHT_SHADER, ADD_EFFECT_TO_BELOW));
            case MULTIPLY -> {
                nodes.add(postBlendNode(id + POST_MULTIPLY_SUFFIX, AvelBuiltinGraph.POST_BELOW_SCALED_SHADER, MULTIPLY_EFFECT_BY_BELOW));
                nodes.add(postBlendNode(id + POST_MIX_SUFFIX, AvelBuiltinGraph.POST_BELOW_REMAINING_SHADER, ADD_REMAINING_BELOW).withCondition(partial));
            }
        }
        return nodes;
    }

    /** Post nodes are left out of view frames, like the {@code avel:post_stack} node. */
    private static AvelGraphCondition postCondition(AvelGraphNode node) {
        if (node.condition().equals(AvelGraphCondition.ALWAYS)) return POST_FRAMES;
        return new AvelGraphCondition.All(List.of(POST_FRAMES, node.condition()));
    }

    private static AvelGraphNode postBlendNode(String id, AvelGraphShader shader, AvelGraphBlend blend) {
        AvelGraphRaster raster = new AvelGraphRaster(blend, Map.of(), AvelGraphDepthTest.OFF);
        return AvelGraphNode.of(id, new AvelGraphWork.Fullscreen(shader, raster, AvelGraphViewport.FULL, false), AvelGraphAccess.sampled(AvelBuiltinGraph.SCREEN_COPY), AvelGraphAccess.color(AvelHostGraphIds.OUTPUT));
    }

    private static AvelGraphBlend postBlend(AvelGraphBlend.Factor sourceColor, AvelGraphBlend.Factor destinationColor) {
        return new AvelGraphBlend(sourceColor, destinationColor, AvelGraphBlend.Factor.ZERO, AvelGraphBlend.Factor.ONE);
    }

    private static AvelGraphResource screenCopyResource() {
        return AvelGraphResource.Texture.of(AvelBuiltinGraph.SCREEN_COPY, AvelHostGraphIds.OUTPUT_FORMAT, AvelGraphSize.SCREEN).withClear(AvelGraphClear.DONT_CARE);
    }

    private void collectTargets(AvelModPass pass) {
        for (AvelModTarget target : pass.targets()) this.modTargets.computeIfAbsent(target.name(), name -> Pattern.compile("\\b" + Pattern.quote(name) + "\\b"));
    }

    /**
     * A disabled final presents the scene color; a fullscreen replacement presents through its program; screen passes
     * draw over the presented image, compute and callback passes run before the scene color is presented.
     */
    private void replaceFinal(ActiveModPass replacement) {
        String finalNode = this.overlay.finalNode();
        String finalTarget = this.overlay.finalTarget();
        AvelGraphPin pin = this.pipeline.node(finalNode).pin();
        AvelGraphNode sceneCopy = new AvelGraphNode(finalNode, AvelGraphWork.COPY, List.of(AvelGraphAccess.of(AvelIrisGraphImporter.colorTarget(0), AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(finalTarget, AvelGraphUsage.COPY_TARGET)), AvelGraphCondition.ALWAYS, pin, true);
        if (replacement == null) {
            this.edits.add(builtin(new AvelGraphOperation.Replace(sceneCopy)));
            return;
        }
        AvelModPass pass = replacement.pass();
        switch (pass.kind()) {
            case FULLSCREEN -> {
                AvelEffectProgram program = program(pass, List.of(finalTarget));
                List<AvelGraphAccess> accesses = new ArrayList<>(reads(program, AvelStage.FINAL));
                accesses.add(AvelGraphAccess.color(finalTarget));
                this.edits.add(builtin(new AvelGraphOperation.Replace(new AvelGraphNode(finalNode, fullscreen(pass), accesses, AvelGraphCondition.ALWAYS, pin, true))));
            }
            case SCREEN -> {
                this.edits.add(builtin(new AvelGraphOperation.Replace(sceneCopy)));
                insertAfter(this.overlay.presented(), replacement, AvelStage.FINAL);
            }
            case COMPUTE, CALLBACK -> {
                this.edits.add(builtin(new AvelGraphOperation.Replace(sceneCopy)));
                insertNodes(replacement, AvelStage.FINAL, new AvelGraphPosition.Node(finalNode, AvelGraphOperation.Placement.BEFORE));
            }
        }
    }

    private void disable(String program) {
        for (String node : this.stages.nodes(program)) this.edits.add(new AvelGraphEdit(CONTROL_OWNER, PRIORITY, new AvelGraphOperation.Disable(node)));
    }

    /** The step stays in the graph switched off, so passes placed around it keep their place; the mod pass runs after it. */
    private void replace(String program, ActiveModPass replacement) {
        List<String> nodes = this.stages.nodes(program);
        if (nodes.isEmpty()) return;
        for (String node : nodes) this.edits.add(mod(replacement, new AvelGraphOperation.Disable(node)));
        insertAfter(nodes.get(nodes.size() - 1), replacement, this.stages.stageOf(program));
    }

    private void insert(AvelPassPoint point, List<ActiveModPass> passes) {
        AvelGraphPosition position = this.stages.position(point);
        if (position == null) return;
        if (position instanceof AvelGraphPosition.Node node && node.placement() == AvelGraphOperation.Placement.AFTER) {
            String after = node.node().equals(this.overlay.finalNode()) ? this.overlay.overlaysEnd() : node.node();
            for (ActiveModPass active : passes) insertAfter(after, active, point.stage());
            return;
        }
        for (ActiveModPass active : passes) insertNodes(active, point.stage(), position);
    }

    /** Passes after one node run in insertion order, each after the previous one. */
    private void insertAfter(String node, ActiveModPass active, AvelStage stage) {
        String previous = this.lastAfter.getOrDefault(node, node);
        String last = insertNodes(active, stage, new AvelGraphPosition.Node(previous, AvelGraphOperation.Placement.AFTER));
        this.lastAfter.put(node, last);
    }

    private String insertNodes(ActiveModPass active, AvelStage stage, AvelGraphPosition position) {
        List<AvelGraphNode> nodes = nodes(active, stage);
        List<AvelGraphResource> resources = resources(active.pass());
        AvelGraphPosition next = position;
        for (int i = 0; i < nodes.size(); i++) {
            this.edits.add(mod(active, new AvelGraphOperation.Insert(next, nodes.get(i), i == 0 ? resources : List.of())));
            next = new AvelGraphPosition.Node(nodes.get(i).id(), AvelGraphOperation.Placement.AFTER);
        }
        return nodes.get(nodes.size() - 1).id();
    }

    /** Nodes of one mod pass: a screen pass copies the output it draws over first. */
    private List<AvelGraphNode> nodes(ActiveModPass active, AvelStage stage) {
        AvelModPass pass = active.pass();
        String id = NODE_PREFIX + pass.id();
        return switch (pass.kind()) {
            case FULLSCREEN -> List.of(fullscreenNode(id, pass, stage));
            case SCREEN -> {
                AvelGraphNode copy = AvelGraphNode.of(id + SCREEN_COPY_SUFFIX, AvelGraphWork.COPY, AvelGraphAccess.of(AvelHostGraphIds.OUTPUT, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(AvelBuiltinGraph.SCREEN_COPY, AvelGraphUsage.COPY_TARGET));
                AvelEffectProgram program = program(pass, List.of(AvelHostGraphIds.OUTPUT));
                List<AvelGraphAccess> accesses = new ArrayList<>(reads(program, stage));
                accesses.add(AvelGraphAccess.color(AvelHostGraphIds.OUTPUT));
                yield List.of(copy, AvelGraphNode.of(id, fullscreen(pass)).withAccesses(accesses));
            }
            case COMPUTE -> List.of(computeNode(id, pass, stage));
            case CALLBACK -> {
                this.callbacks.put(id, new Callback(active, stage));
                yield List.of(AvelGraphNode.of(id, new AvelGraphWork.External(id)).withAccesses(callbackAccesses()).withPin(AvelBuiltinGraph.SIDE_EFFECT));
            }
        };
    }

    /** Pinned like the pack's own compute programs: its image and buffer writes (colorimgN, mod buffers) are not accesses. */
    private AvelGraphNode computeNode(String id, AvelModPass pass, AvelStage stage) {
        AvelEffectProgram program = program(pass, List.of());
        int[] groups = pass.workGroups();
        AvelGraphDispatch dispatch = groups != null ? new AvelGraphDispatch.Groups(groups[0], groups[1], groups[2]) : new AvelGraphDispatch.Scaled(1.0f, 1.0f);
        return AvelGraphNode.of(id, new AvelGraphWork.Compute(program.shader(), dispatch)).withAccesses(reads(program, stage)).withPin(AvelBuiltinGraph.SIDE_EFFECT);
    }

    /** A pass a post effect runs before its shader: a compute pass or one into mod targets, as {@code withPassesBefore} checks. */
    private AvelGraphNode offscreenNode(AvelModPass pass) {
        String id = NODE_PREFIX + pass.id();
        return pass.kind() == AvelModPass.Kind.COMPUTE ? computeNode(id, pass, AvelStage.FINAL) : fullscreenNode(id, pass, AvelStage.FINAL);
    }

    /** A pass into colortex buffers flips them like a composite pass; one into mod targets writes them in place. */
    private AvelGraphNode fullscreenNode(String id, AvelModPass pass, AvelStage stage) {
        List<String> written = new ArrayList<>();
        if (pass.targets().isEmpty()) {
            for (int buffer : pass.drawBuffers()) written.add(AvelIrisGraphImporter.colorTarget(buffer));
        } else {
            for (AvelModTarget target : pass.targets()) written.add(target.name());
        }
        AvelEffectProgram program = program(pass, pass.targets().isEmpty() ? List.of() : written);
        List<AvelGraphAccess> accesses = new ArrayList<>(reads(program, stage));
        for (String target : written) accesses.add(AvelGraphAccess.color(target));
        AvelGraphPin pin = pass.targets().isEmpty() ? new AvelGraphPin.Classic(written, true) : AvelGraphPin.FREE;
        return new AvelGraphNode(id, fullscreen(pass), accesses, AvelGraphCondition.ALWAYS, pin, true);
    }

    private static AvelGraphWork.Fullscreen fullscreen(AvelModPass pass) {
        return new AvelGraphWork.Fullscreen(shader(pass), AvelGraphRaster.SCREEN, AvelGraphViewport.FULL, false);
    }

    private static AvelGraphShader shader(AvelModPass pass) {
        return AvelGraphShader.of(SHADER_PREFIX + pass.id());
    }

    /**
     * A callback gets the GL ids of every color buffer and scene depth through {@code AvelPassContext}, so its node
     * reads and writes all of them.
     */
    private List<AvelGraphAccess> callbackAccesses() {
        List<AvelGraphAccess> accesses = new ArrayList<>();
        for (int index = 0; index < AvelModPass.COLOR_TARGET_COUNT; index++) {
            String target = AvelIrisGraphImporter.colorTarget(index);
            if (this.pipeline.resource(target) != null) accesses.add(AvelGraphAccess.of(target, AvelGraphUsage.STORAGE_READ_WRITE));
        }
        for (String depth : List.of(AvelHostGraphIds.MAIN_DEPTH, AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS, AvelHostGraphIds.DEPTH_WITHOUT_HAND)) {
            if (this.pipeline.resource(depth) != null) accesses.add(AvelGraphAccess.sampled(depth));
        }
        return accesses;
    }

    /** Program of the pass with the samplers and reads the pack's own programs get, plus the mod targets it samples. */
    private AvelEffectProgram program(AvelModPass pass, List<String> colorOutputs) {
        AvelProgramSource source = AvelProgramSource.synthetic(this.dimension, programKind(pass), shaderStages(pass));
        Map<String, String> samplers = new LinkedHashMap<>(this.facts.samplers(source, 0));
        for (Map.Entry<String, Pattern> target : this.modTargets.entrySet()) {
            if (target.getValue().matcher(pass.source()).find()) samplers.put(target.getKey(), target.getKey());
        }
        if (readsScreenCopy(pass)) samplers.put(AvelBuiltinGraph.SCREEN_COPY, AvelBuiltinGraph.SCREEN_COPY);
        AvelEffectProgram program = new AvelEffectProgram(shader(pass), source, samplers, colorOutputs);
        this.programs.add(program);
        return program;
    }

    /** A pass from the deferred group on samples the merged scene depths, as the pack's own programs there do. */
    private List<AvelGraphAccess> reads(AvelEffectProgram program, AvelStage stage) {
        Set<AvelGraphAccess> accesses = new LinkedHashSet<>();
        for (AvelGraphAccess access : this.facts.reads(program.source(), 0)) accesses.add(this.existingDepth(access));
        for (String target : this.modTargets.keySet()) {
            if (program.samplers().containsKey(target)) accesses.add(AvelGraphAccess.sampled(target));
        }
        if (program.samplers().containsKey(AvelBuiltinGraph.SCREEN_COPY)) accesses.add(AvelGraphAccess.sampled(AvelBuiltinGraph.SCREEN_COPY));
        List<AvelGraphAccess> reads = List.copyOf(accesses);
        return this.overlay.mergesSceneDepth() && stage.compareTo(AvelStage.DEFERRED) >= 0 ? AvelBuiltinGraph.mergedReads(reads) : reads;
    }

    /** A native pack keeps the depths without translucents or hand only when it samples them; the main depth stands in. */
    private AvelGraphAccess existingDepth(AvelGraphAccess access) {
        boolean isCopy = access.resource().equals(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS) || access.resource().equals(AvelHostGraphIds.DEPTH_WITHOUT_HAND);
        return isCopy && this.pipeline.resource(access.resource()) == null ? access.rebound(this.pipeline.resource(AvelHostGraphIds.MAIN_DEPTH)) : access;
    }

    /** Mod targets and the screen copy; every pass brings its own, equal declarations merge. */
    private List<AvelGraphResource> resources(AvelModPass pass) {
        List<AvelGraphResource> resources = new ArrayList<>();
        if (readsScreenCopy(pass)) resources.add(screenCopyResource());
        for (AvelModTarget target : pass.targets()) {
            AvelGraphSampler sampler = target.linear() ? AvelGraphSampler.LINEAR_CLAMP : AvelGraphSampler.NEAREST_CLAMP;
            AvelGraphSize size = target.scale() == 1.0f ? AvelGraphSize.RENDER : new AvelGraphSize.Scaled(target.scale(), target.scale(), AvelGraphSize.Rounding.DOWN);
            resources.add(AvelGraphResource.Texture.of(target.name(), target.format().name(), size).withClear(AvelGraphClear.KEEP).withSampler(sampler));
        }
        return resources;
    }

    /**
     * A screen pass samples the copy of the output it draws over; the passes a post effect runs before its shader see
     * the image below the effect through the same sampler.
     */
    private static boolean readsScreenCopy(AvelModPass pass) {
        return pass.kind() == AvelModPass.Kind.SCREEN || pass.kind() != AvelModPass.Kind.CALLBACK && SCREEN_COPY_SAMPLER.matcher(pass.source()).find();
    }

    private static AvelGraphEdit builtin(AvelGraphOperation operation) {
        return new AvelGraphEdit(AvelBuiltinGraph.OWNER, AvelBuiltinGraph.PRIORITY, operation);
    }

    private static AvelGraphEdit mod(ActiveModPass active, AvelGraphOperation operation) {
        return new AvelGraphEdit(active.owner(), PRIORITY, operation);
    }
}
