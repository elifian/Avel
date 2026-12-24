package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditor;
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
import dev.elifian.avel.common.pack.graph.AvelIrisGraph;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.program.AvelTransformCompiler;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Edits that put Avel's own frame work into a pack graph: the centre depth read and the scene depth
 * merge before the composite group, the merge also before the deferred group, and after the pack's final node the
 * upscaler, the overlays and the post stack. A pure function of the pipeline and the settings; per-frame choices are
 * flags, so only a settings change recompiles.
 */
public final class AvelBuiltinGraph {
    public static final String OWNER = "avel";
    /** Below every mod and user edit: they apply over the built-ins and may place work around them. */
    public static final int PRIORITY = Integer.MIN_VALUE;
    public static final String UPSCALE_INPUT = "avel_upscaleInput";
    public static final String SCREEN_COPY = "avel_screen";
    public static final String GEOMETRY_DEPTH = "avel_geometryDepth";
    public static final String SKY_OVERRIDE = "avel_skyOverride";
    /** Foliage sway motion gbuffer programs write for the temporal upscaler, named as the compiler's extra output. */
    public static final String SWAY_MOTION = AvelTransformCompiler.SWAY_MOTION_OUTPUT;
    public static final String TEMPORAL = "avel:temporal";
    public static final String FSR = "avel:fsr";
    public static final String SKY_TINT = "avel:sky_tint";
    public static final String SKY_COMPOSITE = "avel:sky_composite";
    public static final String EXPOSURE_DARKEN = "avel:exposure_darken";
    public static final String EXPOSURE_BRIGHTEN = "avel:exposure_brighten";
    public static final String POST_STACK = "avel:post_stack";
    public static final String CENTER_DEPTH = "avel:center_depth";
    public static final String SCENE_DEPTH_MERGE = "avel:scene_depth_merge";
    public static final String DEFERRED_SCENE_DEPTH_MERGE = "avel:scene_depth_merge_deferred";
    /** Host flag of the frames where the sky tint covers the screen: {@code skyTintCoverage() > 0}. */
    public static final String SKY_TINT_FLAG = "avel_sky_tint";
    /** Host flag of the frames that drew the sky override: {@code AvelSkyOverride.isUsedThisFrame}. */
    public static final String SKY_COMPOSITE_FLAG = "avel_sky_composite";
    public static final String EXPOSURE_DARKEN_FLAG = "avel_exposure_darken";
    public static final String EXPOSURE_BRIGHTEN_FLAG = "avel_exposure_brighten";
    /** Host flag of the frames a secondary view renders; the post stack runs for the player's view only. */
    public static final String VIEW_FRAME = "avel_view_frame";
    public static final AvelGraphShader SKY_TINT_SHADER = AvelGraphShader.of("avel/sky_tint");
    public static final AvelGraphShader SKY_COMPOSITE_SHADER = AvelGraphShader.of("avel/sky_composite");
    public static final AvelGraphShader EXPOSURE_SHADER = AvelGraphShader.of("avel/exposure");
    /** Post stack blends: the image below weighted by the remaining weight, with the weight as alpha, scaled by the weight. */
    public static final AvelGraphShader POST_BELOW_REMAINING_SHADER = AvelGraphShader.of("avel/post_below_remaining");
    public static final AvelGraphShader POST_BELOW_WEIGHT_SHADER = AvelGraphShader.of("avel/post_below_weight");
    public static final AvelGraphShader POST_BELOW_SCALED_SHADER = AvelGraphShader.of("avel/post_below_scaled");
    /** Kept although it writes nothing the graph sees: the work sets uniforms and fills textures the pack reads by name. */
    public static final AvelGraphPin SIDE_EFFECT = new AvelGraphPin.Classic(List.of(), false);
    private static final float NEUTRAL_EXPOSURE = 1.0f;
    private static final AvelGraphBlend SKY_OVER_PACK = new AvelGraphBlend(AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.ONE_MINUS_SRC_ALPHA, AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.ONE_MINUS_SRC_ALPHA);
    private static final AvelGraphBlend DARKEN = new AvelGraphBlend(AvelGraphBlend.Factor.ZERO, AvelGraphBlend.Factor.SRC_COLOR, AvelGraphBlend.Factor.ZERO, AvelGraphBlend.Factor.ONE);
    private static final AvelGraphBlend BRIGHTEN = new AvelGraphBlend(AvelGraphBlend.Factor.DST_COLOR, AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.ZERO, AvelGraphBlend.Factor.ONE);
    /** Scene depths the merge reads, in the order of {@link #MERGED_DEPTHS}. */
    public static final List<String> SCENE_DEPTHS = List.of(AvelHostGraphIds.MAIN_DEPTH, AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS, AvelHostGraphIds.DEPTH_WITHOUT_HAND);
    /** R32F copies of the scene depths with a geometry source's depth merged in; programs after the merge sample them. */
    public static final List<String> MERGED_DEPTHS = List.of("avel_sceneDepth0", "avel_sceneDepth1", "avel_sceneDepth2");
    private static final String MERGED_DEPTH_FORMAT = "R32F";
    private static final String SWAY_MOTION_FORMAT = "RGBA16F";
    private static final List<AvelGraphResource> MERGED_DEPTH_RESOURCES = mergedDepthResources();

    private AvelBuiltinGraph() {
    }

    /** Upscaling of the final image: a scaled render always upscales, a native one only resolves temporally. */
    public enum Upscale {
        NONE,
        SPATIAL,
        TEMPORAL;

        /**
         * @param isScaled whether the render size is below the screen size
         * @param isFsrAvailable whether the FSR pipelines built
         * @param isTemporalActive whether the temporal upscaler is configured and available
         */
        public static Upscale of(boolean isScaled, boolean isFsrAvailable, boolean isTemporalActive) {
            boolean isTemporal = isFsrAvailable && isTemporalActive;
            boolean upscales = isScaled ? isFsrAvailable : isTemporal;
            if (!upscales) return NONE;
            return isTemporal ? TEMPORAL : SPATIAL;
        }
    }

    /**
     * @param appliesSkyColor whether the pack tints its own sky, which drops the sky tint overlay
     * @param readsCenterDepth whether the pack reads {@code centerDepthSmooth} and compute shaders exist
     * @param mergesSceneDepth whether a geometry source registered a scene depth range and the executor supports compute
     *        shaders with image load/store, which the merge runs on
     */
    public record Settings(Upscale upscale, boolean appliesSkyColor, boolean readsCenterDepth, boolean mergesSceneDepth) {
    }

    /** Where the pack's deferred and composite work begins. */
    public record Points(AvelGraphPosition beforeDeferred, AvelGraphPosition beforeComposite) {
        /** The merges run right before the deferred and composite groups. */
        public static Points iris(AvelIrisGraph graph) {
            return new Points(graph.stages().position(AvelPassPoint.stageStart(AvelStage.DEFERRED)), graph.stages().position(AvelPassPoint.stageStart(AvelStage.COMPOSITE)));
        }

        /** A native graph has no groups: deferred work follows the hand segment, composite work the last segment. */
        public static Points nativeGraph() {
            return new Points(new AvelGraphPosition.Anchor(AvelGraphAnchor.HAND, AvelGraphOperation.Placement.AFTER), new AvelGraphPosition.Anchor(AvelGraphAnchor.REST, AvelGraphOperation.Placement.AFTER));
        }
    }

    /**
     * Built-in edits and where they leave the final image.
     *
     * @param finalNode pack node that writes the frame output
     * @param finalTarget resource the final node writes after the edits: the output, or the upscaler input
     * @param presented node after which the output holds the final image at screen size
     * @param overlaysEnd last node before the post stack; mod passes after the final pass follow it
     * @param mergesSceneDepth whether programs from the deferred group on sample {@link #MERGED_DEPTHS}
     */
    public record Overlay(List<AvelGraphEdit> edits, String finalNode, String finalTarget, String presented, String overlaysEnd, boolean mergesSceneDepth) {
        public Overlay {
            edits = List.copyOf(edits);
        }
    }

    public static Overlay edits(AvelGraphPipeline pipeline, Points points, Settings settings) {
        List<AvelGraphEdit> edits = new ArrayList<>();
        String finalNode = finalNode(pipeline);
        if (settings.readsCenterDepth() || settings.mergesSceneDepth()) {
            List<AvelGraphNode> beforeComposite = new ArrayList<>();
            if (settings.readsCenterDepth()) beforeComposite.add(external(CENTER_DEPTH, CENTER_DEPTH, sampledDepths(pipeline, List.of(AvelHostGraphIds.MAIN_DEPTH))).withPin(SIDE_EFFECT));
            if (settings.mergesSceneDepth()) {
                insertSequence(edits, points.beforeDeferred(), List.of(sceneDepthMerge(pipeline, DEFERRED_SCENE_DEPTH_MERGE)), MERGED_DEPTH_RESOURCES);
                beforeComposite.add(sceneDepthMerge(pipeline, SCENE_DEPTH_MERGE));
            }
            insertSequence(edits, points.beforeComposite(), beforeComposite, List.of());
        }
        String finalTarget = AvelHostGraphIds.OUTPUT;
        List<AvelGraphNode> afterFinal = new ArrayList<>();
        List<AvelGraphResource> resources = new ArrayList<>();
        if (settings.upscale() != Upscale.NONE) {
            finalTarget = UPSCALE_INPUT;
            resources.add(AvelGraphResource.Texture.of(UPSCALE_INPUT, AvelHostGraphIds.OUTPUT_FORMAT, AvelGraphSize.RENDER));
            edits.add(edit(new AvelGraphOperation.Replace(retarget(pipeline.node(finalNode), UPSCALE_INPUT))));
            afterFinal.add(settings.upscale() == Upscale.TEMPORAL ? temporal(pipeline) : external(FSR, FSR, List.of(AvelGraphAccess.sampled(UPSCALE_INPUT), output())));
        }
        if (settings.upscale() == Upscale.TEMPORAL && pipeline.resource(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS) == null) {
            insertSequence(edits, points.beforeDeferred(), List.of(solidDepthCopy()), List.of(AvelGraphResource.Texture.of(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS, AvelHostGraphIds.DEPTH_FORMAT, AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE)));
        }
        if (settings.upscale() == Upscale.TEMPORAL) resources.add(AvelGraphResource.Texture.of(SWAY_MOTION, SWAY_MOTION_FORMAT, AvelGraphSize.RENDER).withSampler(AvelGraphSampler.NEAREST_CLAMP));
        String presented = afterFinal.isEmpty() ? finalNode : afterFinal.get(0).id();
        List<AvelGraphAccess> depthReads = sampledDepths(pipeline, List.of(AvelHostGraphIds.MAIN_DEPTH));
        if (!settings.appliesSkyColor()) afterFinal.add(overlay(SKY_TINT, SKY_TINT_SHADER, DARKEN, SKY_TINT_FLAG, depthReads));
        afterFinal.add(overlay(SKY_COMPOSITE, SKY_COMPOSITE_SHADER, SKY_OVER_PACK, SKY_COMPOSITE_FLAG, depthReads));
        afterFinal.add(overlay(EXPOSURE_DARKEN, EXPOSURE_SHADER, DARKEN, EXPOSURE_DARKEN_FLAG, List.of()));
        afterFinal.add(overlay(EXPOSURE_BRIGHTEN, EXPOSURE_SHADER, BRIGHTEN, EXPOSURE_BRIGHTEN_FLAG, List.of()));
        String overlaysEnd = afterFinal.get(afterFinal.size() - 1).id();
        afterFinal.add(external(POST_STACK, POST_STACK, List.of(output())).withCondition(new AvelGraphCondition.Not(new AvelGraphCondition.Flag(VIEW_FRAME))));
        insertSequence(edits, new AvelGraphPosition.Node(finalNode, AvelGraphOperation.Placement.AFTER), afterFinal, resources);
        if (settings.upscale() == Upscale.TEMPORAL) attachSwayMotion(edits, pipeline);
        if (settings.mergesSceneDepth()) rebindSceneDepths(edits, pipeline, AvelGraphEditor.insertionIndex(pipeline, points.beforeDeferred()));
        return new Overlay(edits, finalNode, finalTarget, presented, overlaysEnd, settings.mergesSceneDepth());
    }

    /**
     * The scene depths with the merged copies of the same index in their place, for a node of a mod pass that runs
     * after the merge and reads them under their own names.
     */
    public static List<AvelGraphAccess> mergedReads(List<AvelGraphAccess> reads) {
        List<AvelGraphAccess> rebound = new ArrayList<>(reads.size());
        for (AvelGraphAccess access : reads) {
            int index = SCENE_DEPTHS.indexOf(access.resource());
            rebound.add(index >= 0 && access.usage().isBinding() ? access.rebound(MERGED_DEPTH_RESOURCES.get(index)) : access);
        }
        return rebound;
    }

    /** Reads the scene depths the pipeline has and writes every merged copy, kept in program order. */
    private static AvelGraphNode sceneDepthMerge(AvelGraphPipeline pipeline, String id) {
        List<AvelGraphAccess> accesses = sampledDepths(pipeline, SCENE_DEPTHS);
        for (String merged : MERGED_DEPTHS) accesses.add(AvelGraphAccess.of(merged, AvelGraphUsage.STORAGE_WRITE));
        return external(id, SCENE_DEPTH_MERGE, accesses).withPin(SIDE_EFFECT);
    }

    private static List<AvelGraphResource> mergedDepthResources() {
        List<AvelGraphResource> resources = new ArrayList<>(MERGED_DEPTHS.size());
        for (String merged : MERGED_DEPTHS) resources.add(AvelGraphResource.Texture.of(merged, MERGED_DEPTH_FORMAT, AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE).withSampler(AvelGraphSampler.NEAREST_CLAMP));
        return resources;
    }

    /**
     * Points every pass program from the deferred merge on at the merged copies. Scene draws test against the scene depths
     * and keep sampling them; built-in and mod effects look the scene depths up by id.
     */
    private static void rebindSceneDepths(List<AvelGraphEdit> edits, AvelGraphPipeline pipeline, int firstNode) {
        List<AvelGraphNode> nodes = pipeline.nodes();
        for (int i = firstNode; i < nodes.size(); i++) {
            AvelGraphNode node = nodes.get(i);
            if (node.work() instanceof AvelGraphWork.External || node.work() instanceof AvelGraphWork.SceneDraw) continue;
            for (int index = 0; index < SCENE_DEPTHS.size(); index++) {
                if (bindsResource(node, SCENE_DEPTHS.get(index))) edits.add(edit(new AvelGraphOperation.Rebind(node.id(), SCENE_DEPTHS.get(index), MERGED_DEPTHS.get(index))));
            }
        }
    }

    private static boolean bindsResource(AvelGraphNode node, String resource) {
        for (AvelGraphAccess access : node.accesses()) {
            if (access.resource().equals(resource) && access.usage().isBinding()) return true;
        }
        return false;
    }

    /** Flag of the exposure overlay this exposure needs, or null at neutral exposure. */
    public static String exposureFlag(float exposure) {
        if (exposure == NEUTRAL_EXPOSURE) return null;
        return exposure < NEUTRAL_EXPOSURE ? EXPOSURE_DARKEN_FLAG : EXPOSURE_BRIGHTEN_FLAG;
    }

    /** Programs of the overlay nodes and the post stack blends, registered for the pipeline's dimension. */
    public static List<AvelEffectProgram> programs(AvelDimension dimension) {
        return List.of(overlayProgram(dimension, SKY_TINT_SHADER, "runtime/sky_tint.fsh"), overlayProgram(dimension, SKY_COMPOSITE_SHADER, "runtime/sky_override_composite.fsh"), overlayProgram(dimension, EXPOSURE_SHADER, "runtime/exposure.fsh"), overlayProgram(dimension, POST_BELOW_REMAINING_SHADER, "runtime/post/below_weighted_by_remaining.fsh"), overlayProgram(dimension, POST_BELOW_WEIGHT_SHADER, "runtime/post/below_with_effect_weight.fsh"), overlayProgram(dimension, POST_BELOW_SCALED_SHADER, "runtime/post/below_scaled_by_weight.fsh"));
    }

    /** Last node that writes the frame output: the pack's final program, or the copy that presents the scene color. */
    public static String finalNode(AvelGraphPipeline pipeline) {
        List<AvelGraphNode> nodes = pipeline.nodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            for (AvelGraphAccess access : nodes.get(i).accesses()) {
                if (access.resource().equals(AvelHostGraphIds.OUTPUT) && access.usage().writes()) return nodes.get(i).id();
            }
        }
        throw new IllegalArgumentException("Pipeline writes no " + AvelHostGraphIds.OUTPUT);
    }

    /** The node with its writes of the output moved to target; the final pass renders unblended into the upscaler input. */
    public static AvelGraphNode retarget(AvelGraphNode node, String target) {
        List<AvelGraphAccess> accesses = new ArrayList<>(node.accesses().size());
        for (AvelGraphAccess access : node.accesses()) {
            boolean isOutputWrite = access.resource().equals(AvelHostGraphIds.OUTPUT) && access.usage().writes();
            accesses.add(isOutputWrite ? redirected(access, target) : access);
        }
        AvelGraphNode retargeted = node.withAccesses(accesses);
        if (!(node.work() instanceof AvelGraphWork.Fullscreen fullscreen)) return retargeted;
        AvelGraphRaster raster = new AvelGraphRaster(AvelGraphBlend.OFF, Map.of(), fullscreen.raster().depthTest());
        return retargeted.withWork(new AvelGraphWork.Fullscreen(fullscreen.shader(), raster, fullscreen.viewport(), fullscreen.isWindowed()));
    }

    /** The write aimed at target; a program keeps the name it draws to, a copy has none. */
    private static AvelGraphAccess redirected(AvelGraphAccess write, String target) {
        String binding = write.usage() == AvelGraphUsage.COLOR_ATTACHMENT ? write.binding() : target;
        return new AvelGraphAccess(target, write.usage(), write.age(), binding);
    }

    /** Position of the running built-in node's access to resource, or -1 when the graph lacks the resource. */
    public static int access(AvelEffectContext context, String resource) {
        List<AvelGraphAccess> accesses = context.node().accesses();
        for (int i = 0; i < accesses.size(); i++) {
            if (accesses.get(i).resource().equals(resource)) return i;
        }
        return -1;
    }

    /** Inserts nodes in order at position: the first there, each next one after the previous. */
    public static void insertSequence(List<AvelGraphEdit> edits, AvelGraphPosition position, List<AvelGraphNode> nodes, List<AvelGraphResource> resources) {
        AvelGraphPosition next = position;
        for (int i = 0; i < nodes.size(); i++) {
            edits.add(edit(new AvelGraphOperation.Insert(next, nodes.get(i), i == 0 ? resources : List.of())));
            next = new AvelGraphPosition.Node(nodes.get(i).id(), AvelGraphOperation.Placement.AFTER);
        }
    }

    private static AvelGraphEdit edit(AvelGraphOperation operation) {
        return new AvelGraphEdit(OWNER, PRIORITY, operation);
    }

    /**
     * Reads the upscaler input, the depths {@code AvelTemporalUpscaler} reconstructs motion from and the sway motion; a
     * graph without the opaque terrain depth gives it the depth without translucents instead.
     */
    private static AvelGraphNode temporal(AvelGraphPipeline pipeline) {
        List<AvelGraphAccess> accesses = new ArrayList<>();
        accesses.add(AvelGraphAccess.sampled(UPSCALE_INPUT));
        accesses.add(AvelGraphAccess.sampled(AvelHostGraphIds.MAIN_DEPTH));
        accesses.add(AvelGraphAccess.sampled(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS));
        accesses.addAll(sampledDepths(pipeline, List.of(AvelHostGraphIds.OPAQUE_TERRAIN_DEPTH)));
        accesses.add(AvelGraphAccess.sampled(SWAY_MOTION));
        accesses.add(output());
        return external(TEMPORAL, TEMPORAL, accesses);
    }

    /** The upscaler's own depth snapshot for a native graph, which has one only when the pack samples it. */
    private static AvelGraphNode solidDepthCopy() {
        String target = AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS;
        return AvelGraphNode.of("copy:" + target, AvelGraphWork.COPY, AvelGraphAccess.of(AvelHostGraphIds.MAIN_DEPTH, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(target, AvelGraphUsage.COPY_TARGET));
    }

    /**
     * Attaches the sway motion to every scene draw outside the shadow view; only the programs the compiler gives the sway
     * output draw into it, the others leave the attachment out of their outputs.
     */
    private static void attachSwayMotion(List<AvelGraphEdit> edits, AvelGraphPipeline pipeline) {
        for (AvelGraphNode node : pipeline.nodes()) {
            if (node.work() instanceof AvelGraphWork.SceneDraw draw && !draw.view().equals(AvelHostGraphIds.SHADOW)) {
                edits.add(edit(new AvelGraphOperation.Connect(node.id(), AvelGraphAccess.color(SWAY_MOTION))));
            }
        }
    }

    private static List<AvelGraphAccess> sampledDepths(AvelGraphPipeline pipeline, List<String> depths) {
        List<AvelGraphAccess> accesses = new ArrayList<>(depths.size());
        for (String depth : depths) {
            if (pipeline.resource(depth) != null) accesses.add(AvelGraphAccess.sampled(depth));
        }
        return accesses;
    }

    private static AvelGraphAccess output() {
        return AvelGraphAccess.of(AvelHostGraphIds.OUTPUT, AvelGraphUsage.COLOR_ATTACHMENT);
    }

    private static AvelGraphNode external(String id, String effect, List<AvelGraphAccess> accesses) {
        return new AvelGraphNode(id, new AvelGraphWork.External(effect), accesses, AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
    }

    /** Overlay over the output; its frame resources (geometry depth, sky override) bind as host textures, not accesses. */
    private static AvelGraphNode overlay(String id, AvelGraphShader shader, AvelGraphBlend blend, String flag, List<AvelGraphAccess> reads) {
        List<AvelGraphAccess> accesses = new ArrayList<>(reads);
        accesses.add(output());
        AvelGraphRaster raster = new AvelGraphRaster(blend, Map.of(), AvelGraphDepthTest.OFF);
        AvelGraphWork.Fullscreen work = new AvelGraphWork.Fullscreen(shader, raster, AvelGraphViewport.FULL, false);
        return new AvelGraphNode(id, work, accesses, new AvelGraphCondition.Flag(flag), AvelGraphPin.FREE, true);
    }

    private static AvelEffectProgram overlayProgram(AvelDimension dimension, AvelGraphShader shader, String fragmentPath) {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, AvelModPass.DEFAULT_VERTEX);
        String fragment = AvelShaderResources.load(fragmentPath);
        stages.put(AvelShaderStage.FRAGMENT, fragment);
        AvelProgramSource source = AvelProgramSource.synthetic(dimension, AvelProgramKind.FINAL, stages);
        Map<String, String> samplers = new LinkedHashMap<>();
        for (String sampler : List.of(AvelHostGraphIds.MAIN_DEPTH, GEOMETRY_DEPTH, SKY_OVERRIDE, SCREEN_COPY)) {
            if (fragment.contains(sampler)) samplers.put(sampler, sampler);
        }
        return new AvelEffectProgram(shader, source, samplers, List.of(AvelHostGraphIds.OUTPUT));
    }
}
