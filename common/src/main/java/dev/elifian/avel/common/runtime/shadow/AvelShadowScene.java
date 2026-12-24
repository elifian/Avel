package dev.elifian.avel.common.runtime.shadow;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDrawFilter;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanCondition;
import dev.elifian.avel.common.graph.AvelPlanInputs;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelSceneSource;
import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities.EntityGroup;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowCache;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices.CacheUpdate;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import org.jetbrains.annotations.Nullable;

/**
 * Scene source of the shadow view: draws the casters of each shadow scene step and keeps the static ones (terrain,
 * skirt, geometry sources) in an {@link AvelShadowCache} between shadow frames. A frame that keeps them restores the
 * cache into the step's targets and draws only the live casters over it; the static translucent casters join through
 * the merge after the depth without translucents is taken. The first shadow step of a frame opens the pass and the
 * last one closes it, so a redraw culls terrain once for every step.
 *
 * <p>The cache needs every target a shadow step renders into to be a 2D texture cleared only on
 * {@link AvelHostGraphIds#SHADOW_REDRAW} frames (a kept target holds the casters of earlier frames, which a restore
 * would wipe), opaque terrain in the first shadow step and translucent terrain in at most one; other plans redraw the
 * shadow map every shadow frame.
 */
public final class AvelShadowScene implements AvelSceneSource, AutoCloseable {
    private static final AvelGraphCondition SHADOW_REDRAW = new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_REDRAW);
    /** Slots of the cache's translucent mask, an int bit set. */
    private static final int MAX_SLOTS = Integer.SIZE;

    private final ChaosGpuExecutor executor;
    private final Host host;
    private final Consumer<String> problemReporter;
    private List<Step> steps = List.of();
    private @Nullable Step holdStep;
    private ChaosGpuTextureFormat[] slotFormats = new ChaosGpuTextureFormat[0];
    private float[][] slotClears = new float[0][];
    private boolean[] restoredSlots = new boolean[0];
    private ChaosGpuTexture[] liveColors = new ChaosGpuTexture[0];
    private boolean isCacheable;
    private @Nullable AvelShadowCache cache;
    private AvelShadowDirtyRegion dirtyRegion;
    private CacheUpdate update = CacheUpdate.DIRECT;
    private boolean isOpen;
    private boolean isTerrainOpen;
    private boolean isSodiumDrawingTerrain;
    private boolean holdsEntities;
    private boolean reusesEntities;
    /** Whether the held casters are those of the last shadow frame, which a {@link CacheUpdate#PLAYER} frame restores. */
    private boolean isHeldCurrent;
    private int heldEntityUpdates;

    public AvelShadowScene(ChaosGpuExecutor executor, Host host, Consumer<String> problemReporter) {
        this.executor = executor;
        this.host = host;
        this.problemReporter = problemReporter;
    }

    /**
     * Reads the shadow scene steps of plan. Called whenever the frame binds a plan; the cache of the previous plan is
     * dropped and the next shadow frame redraws.
     *
     * @param formats texture format of a plan resource by index
     */
    public void bind(AvelFramePlan plan, IntFunction<ChaosGpuTextureFormat> formats) {
        List<Step> found = new ArrayList<>();
        List<Integer> slotResources = new ArrayList<>();
        List<float[]> clears = new ArrayList<>();
        boolean restoresTargets = true;
        int depthResource = -1;
        for (AvelPlanStep planStep : plan.steps()) {
            if (!(planStep instanceof AvelPlanStep.Run run) || !(run.node().work() instanceof AvelGraphWork.SceneDraw draw) || !draw.view().equals(AvelHostGraphIds.SHADOW)) continue;
            List<AvelGraphAccess> accesses = run.node().accesses();
            List<Integer> colors = new ArrayList<>();
            List<Integer> slots = new ArrayList<>();
            int depth = -1;
            for (int i = 0; i < accesses.size(); i++) {
                AvelGraphUsage usage = accesses.get(i).usage();
                if (usage != AvelGraphUsage.COLOR_ATTACHMENT && usage != AvelGraphUsage.DEPTH_ATTACHMENT) continue;
                int resource = run.accesses().get(i).resource();
                AvelGraphClear clear = redrawClear(plan.resources().get(resource).definition());
                if (usage == AvelGraphUsage.DEPTH_ATTACHMENT) {
                    restoresTargets &= clear instanceof AvelGraphClear.Depth && (depthResource < 0 || depthResource == resource);
                    depthResource = resource;
                    depth = i;
                    continue;
                }
                int slot = slotResources.indexOf(resource);
                if (slot < 0) {
                    slot = slotResources.size();
                    slotResources.add(resource);
                    clears.add(clear instanceof AvelGraphClear.Color color ? new float[]{color.red(), color.green(), color.blue(), color.alpha()} : null);
                }
                restoresTargets &= clear instanceof AvelGraphClear.Color;
                colors.add(i);
                slots.add(slot);
            }
            restoresTargets &= depth >= 0;
            found.add(new Step(run.node(), run.condition(), draw.filter(), depth, toArray(colors), toArray(slots)));
        }
        this.steps = List.copyOf(found);
        this.holdStep = holdStep(found);
        this.slotFormats = new ChaosGpuTextureFormat[slotResources.size()];
        for (int slot = 0; slot < this.slotFormats.length; slot++) this.slotFormats[slot] = formats.apply(slotResources.get(slot));
        this.slotClears = clears.toArray(new float[0][]);
        this.restoredSlots = new boolean[this.slotFormats.length];
        this.liveColors = new ChaosGpuTexture[this.slotFormats.length];
        this.isCacheable = restoresTargets && this.slotFormats.length <= MAX_SLOTS && drawsTerrainInOrder(found) && this.host.drawsTerrain();
        if (this.cache != null) this.cache.close();
        this.cache = null;
    }

    /**
     * Decides how this frame draws the shadow map; call after the frame uniforms planned the shadow view and before the
     * walk. A fresh cache (a new plan or shadow resolution) holds nothing yet, so its first frame redraws.
     *
     * @return whether the shadow map is redrawn whole, the host flag {@link AvelHostGraphIds#SHADOW_REDRAW}
     */
    public boolean beginFrame(boolean drawsShadowMap, int resolution) {
        if (!drawsShadowMap) return false;
        boolean isFresh = this.cache == null || this.cache.resolution() != resolution;
        if (isFresh) replaceCache(resolution);
        CacheUpdate planned = this.host.plannedUpdate();
        if (planned != CacheUpdate.DIRECT && (!this.isCacheable || !this.cache.isAvailable())) {
            this.host.disableCache();
            planned = CacheUpdate.DIRECT;
        }
        this.update = isFresh ? CacheUpdate.DIRECT : planned;
        return this.update == CacheUpdate.DIRECT;
    }

    @Override
    public void draw(AvelGraphWork.SceneDraw work, AvelEffectContext context) {
        Step step = step(context.node());
        boolean opens = !this.isOpen;
        if (opens) openPass();
        try {
            if (this.update == CacheUpdate.DIRECT) drawRedraw(step);
            else drawCached(step, context, opens);
        } catch (RuntimeException exception) {
            leave();
            throw exception;
        }
        if (isLast(step, context.inputs())) closePass();
    }

    @Override
    public void close() {
        if (this.cache != null) this.cache.close();
        this.cache = null;
    }

    private void replaceCache(int resolution) {
        if (this.cache != null) this.cache.close();
        this.cache = new AvelShadowCache(this.executor, resolution, this.slotFormats, this.slotClears, this.problemReporter);
        this.dirtyRegion = new AvelShadowDirtyRegion(resolution, this.host.distortion());
        this.heldEntityUpdates = 0;
        this.isHeldCurrent = false;
    }

    private void openPass() {
        this.isOpen = true;
        Arrays.fill(this.restoredSlots, false);
        this.host.beginPass();
        if (this.update == CacheUpdate.DIRECT) {
            this.cache.release();
            this.dirtyRegion.invalidate();
            this.isHeldCurrent = false;
        }
        this.host.enterPass();
        if (this.update == CacheUpdate.DIRECT) {
            this.isSodiumDrawingTerrain = this.host.beginTerrain(Host.View.LIVE);
            this.isTerrainOpen = true;
        } else {
            this.host.beginDirtyRegion(this.dirtyRegion);
        }
    }

    private void closePass() {
        leave();
        this.host.endPass(this.update);
    }

    /** Leaves the pass; a failed step leaves it too, so the host state is sane for the rest of the frame. */
    private void leave() {
        this.isOpen = false;
        try {
            if (this.isTerrainOpen) this.host.endTerrain(this.isSodiumDrawingTerrain);
        } finally {
            this.isTerrainOpen = false;
            if (this.update != CacheUpdate.DIRECT) this.dirtyRegion.end();
            this.host.leavePass();
        }
    }

    private void drawRedraw(Step step) {
        if (step.drawsOpaqueTerrain()) this.host.drawOpaqueTerrain(Host.View.LIVE, this.isSodiumDrawingTerrain, CacheUpdate.DIRECT);
        if (step.drawsEntities()) this.host.drawEntities(EntityGroup.ALL, this.dirtyRegion);
        if (step.drawsBlockEntities()) this.host.drawBlockEntities(this.dirtyRegion);
        if (step.drawsOpaqueModCasters()) this.host.drawModCasters(false, this.dirtyRegion);
        this.host.releaseShader();
        if (step.drawsTranslucentTerrain() && this.host.castsTranslucentTerrain()) this.host.drawTranslucentTerrain(Host.View.LIVE, this.isSodiumDrawingTerrain);
        if (step.drawsTranslucentModCasters()) this.host.drawModCasters(true, this.dirtyRegion);
        this.host.releaseShader();
    }

    private void drawCached(Step step, AvelEffectContext context, boolean opens) {
        boolean keepsStatic = this.update == CacheUpdate.KEEP || this.update == CacheUpdate.PLAYER;
        if (opens) {
            if (!keepsStatic) drawStaticOpaque(step, context);
            restoreDepth(context.texture(step.depth()), keepsStatic);
        }
        restoreColors(step, context);
        if (step == this.holdStep) drawHeldCasters(step, context);
        else drawLiveOpaque(step);
        if (step.drawsOpaqueTerrain()) this.host.drawSubLevels(false, this.dirtyRegion);
        this.host.releaseShader();
        if (step.drawsTranslucentTerrain()) {
            boolean castsTranslucent = this.host.castsTranslucentTerrain();
            boolean drawsStatic = !keepsStatic && this.update != CacheUpdate.FIRST_HALF;
            if (drawsStatic && castsTranslucent) drawStaticTranslucent(step, context);
            merge(step, context);
            if (castsTranslucent) this.host.drawSubLevels(true, this.dirtyRegion);
        }
        if (step.drawsTranslucentModCasters()) this.host.drawModCasters(true, this.dirtyRegion);
        this.host.releaseShader();
    }

    /** Draws the static opaque casters into the cache; the second half of a split update then becomes the front. */
    private void drawStaticOpaque(Step step, AvelEffectContext context) {
        boolean drawsFreshView = this.update == CacheUpdate.FIRST_HALF;
        this.host.beginStaticCasters(drawsFreshView);
        this.cache.beginStaticCasters(this.update != CacheUpdate.FULL, this.update != CacheUpdate.SECOND_HALF);
        redirectToCache(step, context);
        boolean isSodium = false;
        try {
            isSodium = this.host.beginTerrain(Host.View.STATIC);
            if (step.drawsOpaqueTerrain()) this.host.drawOpaqueTerrain(Host.View.STATIC, isSodium, this.update);
            this.host.releaseShader();
        } finally {
            endStaticCasters(step, context, isSodium, drawsFreshView);
        }
        if (this.update == CacheUpdate.SECOND_HALF) this.cache.promoteBack();
    }

    /** Draws the static translucent casters into the front layers over the static opaque ones drawn this frame. */
    private void drawStaticTranslucent(Step step, AvelEffectContext context) {
        this.host.beginStaticCasters(false);
        this.cache.beginStaticCasters(false, false);
        this.cache.beginStaticTranslucentCasters();
        redirectToCache(step, context);
        boolean isSodium = false;
        try {
            isSodium = this.host.beginTerrain(Host.View.STATIC);
            this.host.drawTranslucentTerrain(Host.View.STATIC, isSodium);
            this.host.releaseShader();
        } finally {
            endStaticCasters(step, context, isSodium, false);
        }
    }

    private void endStaticCasters(Step step, AvelEffectContext context, boolean isSodium, boolean drawsFreshView) {
        try {
            this.host.endTerrain(isSodium);
            this.host.releaseShader();
        } finally {
            this.cache.endStaticCasters();
            context.redirect(step.depth(), null);
            for (int color : step.colors()) context.redirect(color, null);
            this.host.endStaticCasters(drawsFreshView);
        }
    }

    private void redirectToCache(Step step, AvelEffectContext context) {
        context.redirect(step.depth(), this.cache.depthAttachment(context.texture(step.depth())));
        for (int i = 0; i < step.colors().length; i++) context.redirect(step.colors()[i], this.cache.colorAttachment(step.slots()[i]));
    }

    /**
     * Restores the shadow depth: the held casters while entities wait for their next update or on a player frame, else
     * the static cache. Casters are held for the entity cadence and, while the player moves, for his frames.
     */
    private void restoreDepth(ChaosGpuTexture liveDepth, boolean keepsStatic) {
        int entityCadence = this.host.entityCadence();
        this.holdsEntities = this.holdStep != null && (entityCadence > AvelConfig.MIN_SHADOW_ENTITY_CADENCE || this.host.redrawsOwnCasters());
        if (this.update == CacheUpdate.PLAYER) this.reusesEntities = this.isHeldCurrent;
        else this.reusesEntities = this.holdsEntities && this.update == CacheUpdate.KEEP && this.cache.holdsCasters() && this.heldEntityUpdates + 1 < entityCadence;
        if (this.reusesEntities) this.cache.restoreHeldCasters(liveDepth, this.dirtyRegion);
        else this.cache.restoreOpaqueDepth(liveDepth, this.dirtyRegion, keepsStatic);
    }

    /** Restores the cached colors of the step's slots that no earlier step of the frame restored. */
    private void restoreColors(Step step, AvelEffectContext context) {
        for (int i = 0; i < step.colors().length; i++) {
            int slot = step.slots()[i];
            if (this.restoredSlots[slot]) continue;
            this.cache.restoreColor(slot, context.texture(step.colors()[i]));
            this.restoredSlots[slot] = true;
        }
    }

    /** Live opaque casters of the step that draws every kind entity holding covers; the player always draws live. */
    private void drawHeldCasters(Step step, AvelEffectContext context) {
        if (this.reusesEntities) {
            if (this.update == CacheUpdate.KEEP) this.heldEntityUpdates++;
            if (step.drawsEntities()) this.host.drawEntities(EntityGroup.PLAYER, this.dirtyRegion);
            return;
        }
        if (step.drawsEntities()) this.host.drawEntities(this.holdsEntities ? EntityGroup.OTHERS : EntityGroup.ALL, this.dirtyRegion);
        if (step.drawsBlockEntities()) this.host.drawBlockEntities(this.dirtyRegion);
        if (step.drawsOpaqueModCasters()) this.host.drawModCasters(false, this.dirtyRegion);
        this.isHeldCurrent = this.holdsEntities;
        if (!this.holdsEntities) return;
        this.host.releaseShader();
        this.cache.holdCasters(context.texture(step.depth()), this.dirtyRegion);
        this.heldEntityUpdates = 0;
        if (step.drawsEntities()) this.host.drawEntities(EntityGroup.PLAYER, this.dirtyRegion);
    }

    private void drawLiveOpaque(Step step) {
        if (step.drawsEntities()) this.host.drawEntities(EntityGroup.ALL, this.dirtyRegion);
        if (step.drawsBlockEntities()) this.host.drawBlockEntities(this.dirtyRegion);
        if (step.drawsOpaqueModCasters()) this.host.drawModCasters(false, this.dirtyRegion);
    }

    private void merge(Step step, AvelEffectContext context) {
        for (int i = 0; i < step.colors().length; i++) this.liveColors[step.slots()[i]] = context.texture(step.colors()[i]);
        this.cache.mergeTranslucent(context.texture(step.depth()), this.liveColors, this.dirtyRegion);
        Arrays.fill(this.liveColors, null);
    }

    private Step step(AvelGraphNode node) {
        for (Step step : this.steps) {
            if (step.node() == node) return step;
        }
        throw new IllegalStateException("Shadow scene step " + node.id() + " is not in the bound plan");
    }

    private boolean isLast(Step step, AvelPlanInputs inputs) {
        for (int i = this.steps.indexOf(step) + 1; i < this.steps.size(); i++) {
            if (this.steps.get(i).condition().test(inputs)) return false;
        }
        return true;
    }

    /** Clear of a 2D render target that only redraw frames clear, or null for a target the cache can't restore. */
    private static @Nullable AvelGraphClear redrawClear(AvelGraphResource definition) {
        if (!(definition instanceof AvelGraphResource.Texture texture) || texture.shape() != AvelGraphResource.Shape.TEXTURE_2D || texture.layers() != 1) return null;
        if (!(texture.clear() instanceof AvelGraphClear.When when) || !when.condition().equals(SHADOW_REDRAW)) return null;
        return when.clear();
    }

    /**
     * Whether static casters can be drawn into the cache and restored before any live caster: opaque terrain only in
     * the first step, translucent terrain in at most one.
     */
    private static boolean drawsTerrainInOrder(List<Step> steps) {
        int translucentSteps = 0;
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0 && steps.get(i).drawsOpaqueTerrain()) return false;
            if (steps.get(i).drawsTranslucentTerrain()) translucentSteps++;
        }
        return translucentSteps <= 1;
    }

    /** The one step drawing entities, block entities and opaque mod casters, which held entity casters stand for. */
    private static @Nullable Step holdStep(List<Step> steps) {
        Step held = null;
        for (Step step : steps) {
            if (!step.drawsEntities() && !step.drawsBlockEntities() && !step.drawsOpaqueModCasters()) continue;
            if (held != null) return null;
            held = step;
        }
        return held;
    }

    private static int[] toArray(List<Integer> values) {
        int[] array = new int[values.size()];
        for (int i = 0; i < array.length; i++) array[i] = values.get(i);
        return array;
    }

    /**
     * A shadow scene step with its depth and color attachments as access positions; slots index the cache colors.
     * Static casters draw where the filter takes them, live ones where it takes dynamic casters: entities and block
     * entities by their class, mod casters and sublevels with the entities, translucent mod casters with translucent
     * terrain.
     */
    private record Step(AvelGraphNode node, AvelPlanCondition condition, AvelGraphDrawFilter filter, int depth, int[] colors, int[] slots) {
        boolean drawsOpaqueTerrain() {
            return drawsStatic() && (draws(AvelGraphGeometry.TERRAIN_SOLID) || draws(AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED) || draws(AvelGraphGeometry.TERRAIN_CUTOUT));
        }

        boolean drawsTranslucentTerrain() {
            return drawsStatic() && draws(AvelGraphGeometry.TERRAIN_TRANSLUCENT);
        }

        boolean drawsEntities() {
            return drawsDynamic() && draws(AvelGraphGeometry.ENTITIES);
        }

        boolean drawsBlockEntities() {
            return drawsDynamic() && draws(AvelGraphGeometry.BLOCK_ENTITIES);
        }

        boolean drawsOpaqueModCasters() {
            return drawsEntities();
        }

        boolean drawsTranslucentModCasters() {
            return drawsDynamic() && draws(AvelGraphGeometry.TERRAIN_TRANSLUCENT);
        }

        private boolean draws(AvelGraphGeometry geometry) {
            return this.filter.geometry().contains(geometry);
        }

        private boolean drawsStatic() {
            return this.filter.casters() != AvelGraphDrawFilter.Casters.DYNAMIC;
        }

        private boolean drawsDynamic() {
            return this.filter.casters() != AvelGraphDrawFilter.Casters.STATIC;
        }
    }

    /** The game side of the shadow pass: the planned update, pass state, terrain culling and each kind of caster. */
    public interface Host {
        /** Matrices a draw uses: the live shadow view, or the view static casters are cached in. */
        enum View {
            LIVE,
            STATIC
        }

        CacheUpdate plannedUpdate();

        /** Drops caching for the rest of the pipeline's life; the planner then plans only redraws. */
        void disableCache();

        int entityCadence();

        /** Whether frames until the next shadow frame redraw the own player, so a shadow frame holds the casters before him. */
        boolean redrawsOwnCasters();

        /** {@code shadowDistortion} of the pack, NaN when it has none. */
        float distortion();

        boolean drawsTerrain();

        boolean castsTranslucentTerrain();

        void beginPass();

        void enterPass();

        void beginDirtyRegion(AvelShadowDirtyRegion dirtyRegion);

        void leavePass();

        void endPass(CacheUpdate performed);

        /** @return whether Sodium culls and draws the terrain, else vanilla does */
        boolean beginTerrain(View view);

        void endTerrain(boolean isSodiumDrawingTerrain);

        /** Opaque terrain of the regions update draws, then the terrain skirt and the geometry sources. */
        void drawOpaqueTerrain(View view, boolean isSodiumDrawingTerrain, CacheUpdate update);

        void drawTranslucentTerrain(View view, boolean isSodiumDrawingTerrain);

        void drawEntities(EntityGroup group, AvelShadowDirtyRegion dirtyRegion);

        void drawBlockEntities(AvelShadowDirtyRegion dirtyRegion);

        void drawModCasters(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion);

        /**
         * Draws the moving sublevels (Sable ships) live where their terrain layers draw: a redraw frame draws them with
         * the terrain, the cache leaves them out.
         */
        void drawSubLevels(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion);

        /** Points the static casters at the static view; drawsFreshView first writes it to the frame uniforms. */
        void beginStaticCasters(boolean drawsFreshView);

        void endStaticCasters(boolean drawsFreshView);

        void releaseShader();
    }
}
