package dev.elifian.avel.common.runtime.shadow;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDrawFilter;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanInputs;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Effect context of the shadow scene steps of a plan whose steps render into one live depth and one live color: the
 * live targets, and the redirects the scene sets while it draws into its cache.
 */
final class AvelShadowStepContext implements AvelEffectContext {
    static final String LIVE_DEPTH = "shadowtex0";
    static final String LIVE_COLOR = "shadowcolor0";
    static final String OPAQUE = "opaque";
    static final String TRANSLUCENT = "translucent";
    private static final AvelGraphPin KEPT = new AvelGraphPin.Classic(List.of(), false);
    static final AvelGraphClear.When REDRAW_DEPTH = new AvelGraphClear.When(new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_REDRAW), new AvelGraphClear.Depth(1.0f));
    static final AvelGraphClear.When REDRAW_COLOR = new AvelGraphClear.When(new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_REDRAW), new AvelGraphClear.Color(1.0f, 1.0f, 1.0f, 1.0f));
    private static final Set<AvelGraphGeometry> OPAQUE_GEOMETRY = Set.of(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT, AvelGraphGeometry.ENTITIES, AvelGraphGeometry.BLOCK_ENTITIES);
    static final Set<AvelGraphGeometry> TRANSLUCENT_GEOMETRY = Set.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT, AvelGraphGeometry.TRIPWIRE);
    private static final AvelPlanInputs NO_FLAGS = new AvelPlanInputs() {
        @Override
        public boolean flag(int index) {
            return false;
        }

        @Override
        public float parameter(int index) {
            return 0.0f;
        }
    };

    /** Two shadow steps like the Iris import: opaque casters, then translucent ones, both into shadowtex0 and shadowcolor0. */
    static AvelGraphPipeline plan(AvelGraphClear depthClear, AvelGraphClear colorClear, Set<AvelGraphGeometry> translucentGeometry) {
        AvelGraphSize size = new AvelGraphSize.ShadowMap(AvelHostGraphIds.SHADOW);
        List<AvelGraphResource> resources = List.of(AvelGraphResource.Texture.of(LIVE_DEPTH, "DEPTH32F", size).withClear(depthClear), AvelGraphResource.Texture.of(LIVE_COLOR, "RGBA8", size).withClear(colorClear));
        List<AvelGraphNode> nodes = List.of(shadowStep(OPAQUE, OPAQUE_GEOMETRY), shadowStep(TRANSLUCENT, translucentGeometry));
        return new AvelGraphPipeline(List.of(new AvelGraphView.Camera("camera"), new AvelGraphView.Shadow(AvelHostGraphIds.SHADOW, 1)), resources, nodes, List.of());
    }

    private static AvelGraphNode shadowStep(String id, Set<AvelGraphGeometry> geometry) {
        AvelGraphWork.SceneDraw draw = new AvelGraphWork.SceneDraw(AvelHostGraphIds.SHADOW, new AvelGraphDrawFilter(geometry, AvelGraphDrawFilter.Casters.ALL), 0, Map.of(), AvelGraphShader.of("shadow"), AvelGraphRaster.SCENE, Map.of());
        return new AvelGraphNode(id, draw, List.of(AvelGraphAccess.color(LIVE_COLOR), AvelGraphAccess.depth(LIVE_DEPTH)), AvelGraphCondition.ALWAYS, KEPT, true);
    }

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture liveDepth;
    private final ChaosGpuTexture liveColor;
    private final int resolution;
    private final Map<Integer, ChaosGpuTexture> redirects = new HashMap<>();
    private AvelFramePlan plan;
    private AvelGraphNode node;

    AvelShadowStepContext(ChaosGpuExecutor executor, ChaosGpuTexture liveDepth, ChaosGpuTexture liveColor, int resolution) {
        this.executor = executor;
        this.liveDepth = liveDepth;
        this.liveColor = liveColor;
        this.resolution = resolution;
    }

    void bind(AvelFramePlan plan) {
        this.plan = plan;
    }

    /** Runs the scene over every shadow step of the plan in plan order; before calls back with each step's id. */
    void drawSteps(AvelShadowScene scene, Consumer<String> before) {
        for (AvelPlanStep step : this.plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run) || !(run.node().work() instanceof AvelGraphWork.SceneDraw draw)) continue;
            before.accept(run.node().id());
            this.node = run.node();
            scene.draw(draw, this);
        }
    }

    /** Depth the current step draws into now: a cache depth during a static draw, else the live one. */
    ChaosGpuTexture drawDepth() {
        return drawTarget(AvelGraphUsage.DEPTH_ATTACHMENT, this.liveDepth);
    }

    /** Color the current step draws into now. */
    ChaosGpuTexture drawColor() {
        return drawTarget(AvelGraphUsage.COLOR_ATTACHMENT, this.liveColor);
    }

    private ChaosGpuTexture drawTarget(AvelGraphUsage usage, ChaosGpuTexture live) {
        for (int i = 0; i < this.node.accesses().size(); i++) {
            if (this.node.accesses().get(i).usage() == usage) return this.redirects.getOrDefault(i, live);
        }
        throw new IllegalStateException(this.node.id() + " has no " + usage);
    }

    @Override
    public AvelGraphNode node() {
        return this.node;
    }

    @Override
    public ChaosGpuExecutor executor() {
        return this.executor;
    }

    @Override
    public int accessCount() {
        return this.node.accesses().size();
    }

    @Override
    public AvelGraphUsage usage(int access) {
        return this.node.accesses().get(access).usage();
    }

    @Override
    public AvelGraphResource resource(int access) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void redirect(int access, ChaosGpuTexture texture) {
        if (texture == null) this.redirects.remove(access);
        else this.redirects.put(access, texture);
    }

    @Override
    public ChaosGpuTexture texture(int access) {
        return usage(access) == AvelGraphUsage.DEPTH_ATTACHMENT ? this.liveDepth : this.liveColor;
    }

    @Override
    public ChaosGpuTextureFormat format(int access) {
        return usage(access) == AvelGraphUsage.DEPTH_ATTACHMENT ? ChaosGpuTextureFormat.DEPTH32F : ChaosGpuTextureFormat.RGBA8;
    }

    @Override
    public AvelPlanInputs inputs() {
        return NO_FLAGS;
    }

    @Override
    public int renderWidth() {
        return this.resolution;
    }

    @Override
    public int renderHeight() {
        return this.resolution;
    }

    @Override
    public int screenWidth() {
        return this.resolution;
    }

    @Override
    public int screenHeight() {
        return this.resolution;
    }
}
