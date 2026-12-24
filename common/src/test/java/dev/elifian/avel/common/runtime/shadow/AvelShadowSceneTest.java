package dev.elifian.avel.common.runtime.shadow;

import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.LIVE_COLOR;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.LIVE_DEPTH;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.OPAQUE;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.REDRAW_COLOR;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.REDRAW_DEPTH;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.TRANSLUCENT;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.TRANSLUCENT_GEOMETRY;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.plan;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities.EntityGroup;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices.CacheUpdate;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/**
 * Walks a two-step shadow plan (opaque casters, then translucent ones, both into shadowtex0 and shadowcolor0) through
 * sequences of planned cache updates and records what each step draws and where, and every copy, clear and merge of
 * the cache. Cache textures are named by role and creation count: "opaque depth#2" is the second opaque depth made.
 */
final class AvelShadowSceneTest {
    private static final String CACHE_PREFIX = "avel shadow cache ";
    private static final int RESOLUTION = 64;
    private static final List<String> REDRAW_OPAQUE = List.of("cull LIVE", "opaque terrain LIVE DIRECT -> shadowtex0", "entities ALL -> shadowtex0", "block entities -> shadowtex0", "mod casters -> shadowtex0");
    private static final List<String> LIVE_CASTERS = List.of("entities ALL -> shadowtex0", "block entities -> shadowtex0", "mod casters -> shadowtex0", "sublevels -> shadowtex0");
    private static final String MERGE = "merge -> shadowcolor0+shadowtex0";

    private final List<String> log = new ArrayList<>();
    private final Recorder gpu = new Recorder(this.log);
    private final FakeHost host = new FakeHost();
    private final AvelShadowStepContext context = new AvelShadowStepContext(this.gpu.executor, this.gpu.texture(LIVE_DEPTH), this.gpu.texture(LIVE_COLOR), RESOLUTION);
    private final AvelShadowScene scene = new AvelShadowScene(this.gpu.executor, this.host, problem -> this.log.add("problem " + problem));

    @Test
    void everyUpdateDrawsCopiesAndClearsLikeItsTable() {
        bind(plan(REDRAW_DEPTH, REDRAW_COLOR, TRANSLUCENT_GEOMETRY));
        frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent("translucent terrain LIVE -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass DIRECT"));
        frame(CacheUpdate.FULL, false,
                opaque(List.of("static", "clear opaque depth#1", "clear color0#1", "cull STATIC", "opaque terrain STATIC FULL -> opaque depth#1", "end static", "copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), LIVE_CASTERS),
                translucent("static", "copy opaque depth#1 -> depth#1", "cull STATIC", "translucent terrain STATIC -> depth#1", "end static", MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass FULL"));
        frame(CacheUpdate.KEEP, false, opaque(List.of("copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), LIVE_CASTERS), translucent(MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass KEEP"));
        frame(CacheUpdate.FIRST_HALF, false,
                opaque(List.of("static fresh", "clear opaque depth#2", "clear color0#2", "cull STATIC", "opaque terrain STATIC FIRST_HALF -> opaque depth#2", "end static fresh", "copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), LIVE_CASTERS),
                translucent(MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass FIRST_HALF"));
        frame(CacheUpdate.SECOND_HALF, false,
                opaque(List.of("static", "cull STATIC", "opaque terrain STATIC SECOND_HALF -> opaque depth#2", "end static", "copy opaque depth#2 -> shadowtex0", "copy color0#2 -> shadowcolor0"), LIVE_CASTERS),
                translucent("static", "copy opaque depth#2 -> depth#2", "cull STATIC", "translucent terrain STATIC -> depth#2", "end static", MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass SECOND_HALF"));
        frame(CacheUpdate.KEEP, false, opaque(List.of("copy opaque depth#2 -> shadowtex0", "copy color0#2 -> shadowcolor0"), LIVE_CASTERS), translucent(MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass KEEP"));
        frame(CacheUpdate.FULL, false,
                opaque(List.of("static", "clear opaque depth#2", "clear color0#2", "cull STATIC", "opaque terrain STATIC FULL -> opaque depth#2", "end static", "copy opaque depth#2 -> shadowtex0", "copy color0#2 -> shadowcolor0"), LIVE_CASTERS),
                translucent("static", "copy opaque depth#2 -> depth#2", "cull STATIC", "translucent terrain STATIC -> depth#2", "end static", MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass FULL"));
        frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent("translucent terrain LIVE -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass DIRECT"));
    }

    @Test
    void keptFrameRestoresOnlyTheRegionLiveCastersCovered() {
        this.host.castsTranslucentTerrain = false;
        bind(plan(REDRAW_DEPTH, REDRAW_COLOR, TRANSLUCENT_GEOMETRY));
        frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent("translucent mod casters -> shadowtex0", "end pass DIRECT"));
        frame(CacheUpdate.FULL, false,
                opaque(List.of("static", "clear opaque depth#1", "clear color0#1", "cull STATIC", "opaque terrain STATIC FULL -> opaque depth#1", "end static", "copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), LIVE_CASTERS),
                translucent("translucent mod casters -> shadowtex0", "end pass FULL"));
        for (int i = 0; i < 2; i++) frame(CacheUpdate.KEEP, false, opaque(List.of("copy opaque depth#1 -> shadowtex0 region", "copy color0#1 -> shadowcolor0"), LIVE_CASTERS), translucent("translucent mod casters -> shadowtex0", "end pass KEEP"));
    }

    @Test
    void entitiesWaitForTheirCadenceOverTheHeldCasters() {
        this.host.castsTranslucentTerrain = false;
        this.host.entityCadence = 3;
        bind(plan(REDRAW_DEPTH, REDRAW_COLOR, TRANSLUCENT_GEOMETRY));
        List<String> heldRedraw = List.of("entities OTHERS -> shadowtex0", "block entities -> shadowtex0", "mod casters -> shadowtex0", "copy shadowtex0 -> held casters#1", "entities PLAYER -> shadowtex0", "sublevels -> shadowtex0");
        List<String> reused = List.of("copy held casters#1 -> shadowtex0 region", "copy color0#1 -> shadowcolor0", "entities PLAYER -> shadowtex0", "sublevels -> shadowtex0");
        List<String> translucentKeep = translucent("translucent mod casters -> shadowtex0", "end pass KEEP");
        frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent("translucent mod casters -> shadowtex0", "end pass DIRECT"));
        frame(CacheUpdate.FULL, false,
                opaque(List.of("static", "clear opaque depth#1", "clear color0#1", "cull STATIC", "opaque terrain STATIC FULL -> opaque depth#1", "end static", "copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), heldRedraw),
                translucent("translucent mod casters -> shadowtex0", "end pass FULL"));
        frame(CacheUpdate.KEEP, false, opaque(reused), translucentKeep);
        frame(CacheUpdate.KEEP, false, opaque(reused), translucentKeep);
        frame(CacheUpdate.KEEP, false, opaque(List.of("copy opaque depth#1 -> shadowtex0 region", "copy color0#1 -> shadowcolor0"), heldRedraw), translucentKeep);
    }

    @Test
    void playerFramesRedrawOnlyThePlayerOverCastersHeldThisShadowFrame() {
        this.host.castsTranslucentTerrain = false;
        this.host.redrawsOwnCasters = true;
        bind(plan(REDRAW_DEPTH, REDRAW_COLOR, TRANSLUCENT_GEOMETRY));
        List<String> heldRedraw = List.of("entities OTHERS -> shadowtex0", "block entities -> shadowtex0", "mod casters -> shadowtex0", "copy shadowtex0 -> held casters#1", "entities PLAYER -> shadowtex0", "sublevels -> shadowtex0");
        List<String> staticRestore = List.of("copy opaque depth#1 -> shadowtex0 region", "copy color0#1 -> shadowcolor0");
        frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent("translucent mod casters -> shadowtex0", "end pass DIRECT"));
        frame(CacheUpdate.FULL, false,
                opaque(List.of("static", "clear opaque depth#1", "clear color0#1", "cull STATIC", "opaque terrain STATIC FULL -> opaque depth#1", "end static", "copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), heldRedraw),
                translucent("translucent mod casters -> shadowtex0", "end pass FULL"));
        for (int i = 0; i < 2; i++) {
            frame(CacheUpdate.PLAYER, false, opaque(List.of("copy held casters#1 -> shadowtex0 region", "copy color0#1 -> shadowcolor0", "entities PLAYER -> shadowtex0", "sublevels -> shadowtex0")),
                    translucent("translucent mod casters -> shadowtex0", "end pass PLAYER"));
        }
        this.host.redrawsOwnCasters = false;
        frame(CacheUpdate.KEEP, false, opaque(staticRestore, LIVE_CASTERS), translucent("translucent mod casters -> shadowtex0", "end pass KEEP"));
        frame(CacheUpdate.PLAYER, false, opaque(staticRestore, LIVE_CASTERS), translucent("translucent mod casters -> shadowtex0", "end pass PLAYER"));
    }

    @Test
    void targetsTheCacheCannotRestoreTurnCachingOff() {
        List<AvelGraphPipeline> uncacheable = List.of(plan(AvelGraphClear.KEEP, REDRAW_COLOR, TRANSLUCENT_GEOMETRY), plan(REDRAW_DEPTH, new AvelGraphClear.Color(1.0f, 1.0f, 1.0f, 1.0f), TRANSLUCENT_GEOMETRY), plan(REDRAW_DEPTH, REDRAW_COLOR, Set.of(AvelGraphGeometry.TERRAIN_CUTOUT)));
        for (AvelGraphPipeline pipeline : uncacheable) {
            this.log.clear();
            bind(pipeline);
            frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent(translucentRedraw(pipeline)));
            frame(CacheUpdate.FULL, true, List.of("disable cache"), opaque(REDRAW_OPAQUE), translucent(translucentRedraw(pipeline)));
        }
    }

    @Test
    void newShadowResolutionRedrawsWhateverWasPlanned() {
        bind(plan(REDRAW_DEPTH, REDRAW_COLOR, TRANSLUCENT_GEOMETRY));
        frame(CacheUpdate.DIRECT, true, opaque(REDRAW_OPAQUE), translucent("translucent terrain LIVE -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass DIRECT"));
        frame(CacheUpdate.FULL, false,
                opaque(List.of("static", "clear opaque depth#1", "clear color0#1", "cull STATIC", "opaque terrain STATIC FULL -> opaque depth#1", "end static", "copy opaque depth#1 -> shadowtex0", "copy color0#1 -> shadowcolor0"), LIVE_CASTERS),
                translucent("static", "copy opaque depth#1 -> depth#1", "cull STATIC", "translucent terrain STATIC -> depth#1", "end static", MERGE, "translucent sublevels -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass FULL"));
        this.log.clear();
        this.host.planned = CacheUpdate.KEEP;
        assertEquals(true, this.scene.beginFrame(true, RESOLUTION * 2), "a cache of another resolution holds nothing to keep");
        drawSteps();
        assertEquals(concat(opaque(REDRAW_OPAQUE), translucent("translucent terrain LIVE -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass DIRECT")), this.log);
    }

    /** Second step of a redraw: translucent terrain and mod casters, or the opaque terrain a plan put there. */
    private static String[] translucentRedraw(AvelGraphPipeline pipeline) {
        AvelGraphWork.SceneDraw draw = (AvelGraphWork.SceneDraw) pipeline.node(TRANSLUCENT).work();
        if (draw.filter().geometry().contains(AvelGraphGeometry.TERRAIN_CUTOUT)) return new String[]{"opaque terrain LIVE DIRECT -> shadowtex0", "end pass DIRECT"};
        return new String[]{"translucent terrain LIVE -> shadowtex0", "translucent mod casters -> shadowtex0", "end pass DIRECT"};
    }

    /** Plans one shadow frame, checks SHADOW_REDRAW, draws both steps and compares the record. */
    @SafeVarargs
    private void frame(CacheUpdate planned, boolean redraws, List<String>... expected) {
        this.log.clear();
        this.host.planned = planned;
        assertEquals(redraws, this.scene.beginFrame(true, RESOLUTION), planned + ": SHADOW_REDRAW");
        drawSteps();
        assertEquals(concat(expected), this.log, planned.toString());
    }

    private void drawSteps() {
        this.context.drawSteps(this.scene, id -> this.log.add("step " + id));
    }

    private void bind(AvelGraphPipeline pipeline) {
        AvelFramePlan plan = AvelGraphCompiler.compile(pipeline, "minecraft:overworld");
        this.context.bind(plan);
        this.scene.bind(plan, resource -> ChaosGpuTextureFormat.RGBA8);
    }

    @SafeVarargs
    private static List<String> opaque(List<String>... parts) {
        List<String> step = new ArrayList<>();
        step.add("step " + OPAQUE);
        for (List<String> part : parts) step.addAll(part);
        return step;
    }

    private static List<String> translucent(String... entries) {
        List<String> step = new ArrayList<>();
        step.add("step " + TRANSLUCENT);
        step.addAll(Arrays.asList(entries));
        return step;
    }

    @SafeVarargs
    private static List<String> concat(List<String>... parts) {
        List<String> all = new ArrayList<>();
        for (List<String> part : parts) all.addAll(part);
        return all;
    }

    /** The game side: logs each caster kind with the depth it lands in; entities mark a box near the camera dirty. */
    private final class FakeHost implements AvelShadowScene.Host {
        private CacheUpdate planned = CacheUpdate.DIRECT;
        private boolean castsTranslucentTerrain = true;
        private int entityCadence = 1;
        private boolean redrawsOwnCasters;

        private void record(String entry) {
            AvelShadowSceneTest.this.log.add(entry + " -> " + AvelShadowSceneTest.this.context.drawDepth());
        }

        @Override
        public CacheUpdate plannedUpdate() {
            return this.planned;
        }

        @Override
        public void disableCache() {
            AvelShadowSceneTest.this.log.add("disable cache");
        }

        @Override
        public int entityCadence() {
            return this.entityCadence;
        }

        @Override
        public boolean redrawsOwnCasters() {
            return this.redrawsOwnCasters;
        }

        @Override
        public float distortion() {
            return 0.0f;
        }

        @Override
        public boolean drawsTerrain() {
            return true;
        }

        @Override
        public boolean castsTranslucentTerrain() {
            return this.castsTranslucentTerrain;
        }

        @Override
        public void beginPass() {
        }

        @Override
        public void enterPass() {
        }

        @Override
        public void beginDirtyRegion(AvelShadowDirtyRegion dirtyRegion) {
            dirtyRegion.begin(new Matrix4f(), new Matrix4f().ortho(-16.0f, 16.0f, -16.0f, 16.0f, -16.0f, 16.0f), 0.0, 0.0, 0.0);
        }

        @Override
        public void leavePass() {
        }

        @Override
        public void endPass(CacheUpdate performed) {
            AvelShadowSceneTest.this.log.add("end pass " + performed);
        }

        @Override
        public boolean beginTerrain(View view) {
            AvelShadowSceneTest.this.log.add("cull " + view);
            return false;
        }

        @Override
        public void endTerrain(boolean isSodiumDrawingTerrain) {
        }

        @Override
        public void drawOpaqueTerrain(View view, boolean isSodiumDrawingTerrain, CacheUpdate update) {
            record("opaque terrain " + view + " " + update);
        }

        @Override
        public void drawTranslucentTerrain(View view, boolean isSodiumDrawingTerrain) {
            record("translucent terrain " + view);
        }

        @Override
        public void drawEntities(EntityGroup group, AvelShadowDirtyRegion dirtyRegion) {
            record("entities " + group);
            dirtyRegion.addBox(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
        }

        @Override
        public void drawBlockEntities(AvelShadowDirtyRegion dirtyRegion) {
            record("block entities");
        }

        @Override
        public void drawModCasters(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
            record(isTranslucentPass ? "translucent mod casters" : "mod casters");
        }

        @Override
        public void drawSubLevels(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
            record(isTranslucentPass ? "translucent sublevels" : "sublevels");
        }

        @Override
        public void beginStaticCasters(boolean drawsFreshView) {
            AvelShadowSceneTest.this.log.add(drawsFreshView ? "static fresh" : "static");
        }

        @Override
        public void endStaticCasters(boolean drawsFreshView) {
            AvelShadowSceneTest.this.log.add(drawsFreshView ? "end static fresh" : "end static");
        }

        @Override
        public void releaseShader() {
        }
    }

    /** Executor that names textures and records copies, clears and merges by those names; nothing touches a GPU. */
    private static final class Recorder implements InvocationHandler {
        private final List<String> log;
        private final Map<String, Integer> created = new HashMap<>();
        private final ChaosGpuExecutor executor = (ChaosGpuExecutor) Proxy.newProxyInstance(ChaosGpuExecutor.class.getClassLoader(), new Class<?>[]{ChaosGpuExecutor.class}, this);

        Recorder(List<String> log) {
            this.log = log;
        }

        ChaosGpuTexture texture(String name) {
            return (ChaosGpuTexture) named(ChaosGpuTexture.class, name);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            switch (method.getName()) {
                case "createTexture2D" -> {
                    String role = ((String) arguments[0]).substring(CACHE_PREFIX.length());
                    return texture(role + "#" + this.created.merge(role, 1, Integer::sum));
                }
                case "createRenderTarget" -> {
                    return new Target((ChaosGpuTexture[]) arguments[1], (ChaosGpuTexture) arguments[2]).proxy;
                }
                case "clearRenderTarget" -> this.log.add("clear " + target(arguments[0]).colors.get(0));
                case "clearDepth" -> this.log.add("clear " + target(arguments[0]).depth);
                case "copyTexture" -> this.log.add("copy " + arguments[0] + " -> " + arguments[1] + (arguments.length > 2 ? " region" : ""));
                case "createPipeline" -> {
                    return named(ChaosGpuPipeline.class, "merge pipeline");
                }
                case "beginRenderPass" -> {
                    return Proxy.newProxyInstance(ChaosGpuRenderPass.class.getClassLoader(), new Class<?>[]{ChaosGpuRenderPass.class}, (pass, passMethod, passArguments) -> {
                        if (passMethod.getName().equals("setRenderTarget")) this.log.add("merge -> " + target(passArguments[0]));
                        return defaultValue(pass, passMethod, passArguments, "pass");
                    });
                }
                default -> {
                    return defaultValue(proxy, method, arguments, "executor");
                }
            }
            return null;
        }

        private Target target(Object proxy) {
            return (Target) Proxy.getInvocationHandler(proxy);
        }

        private static Object named(Class<?> type, String name) {
            return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, arguments) -> defaultValue(proxy, method, arguments, name));
        }

        private static Object defaultValue(Object proxy, Method method, Object[] arguments, String name) {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == arguments[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> name;
                };
            }
            Class<?> type = method.getReturnType();
            if (type == boolean.class) return false;
            if (type == int.class) return 0;
            if (type == long.class) return 0L;
            if (type == float.class) return 0.0f;
            if (type == double.class) return 0.0;
            return null;
        }

        private static final class Target implements InvocationHandler {
            private final List<ChaosGpuTexture> colors;
            private final ChaosGpuTexture depth;
            private final ChaosGpuRenderTarget proxy = (ChaosGpuRenderTarget) Proxy.newProxyInstance(ChaosGpuRenderTarget.class.getClassLoader(), new Class<?>[]{ChaosGpuRenderTarget.class}, this);

            Target(ChaosGpuTexture[] colors, ChaosGpuTexture depth) {
                this.colors = List.of(colors.clone());
                this.depth = depth;
            }

            @Override
            public Object invoke(Object proxy, Method method, Object[] arguments) {
                if (method.getName().equals("toString")) return toString();
                return defaultValue(proxy, method, arguments, "target");
            }

            @Override
            public String toString() {
                List<Object> attachments = new ArrayList<>(this.colors);
                if (this.depth != null) attachments.add(this.depth);
                return attachments.stream().map(String::valueOf).collect(Collectors.joining("+"));
            }
        }
    }
}
