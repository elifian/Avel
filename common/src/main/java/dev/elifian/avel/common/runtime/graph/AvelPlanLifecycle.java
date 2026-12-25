package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditProblem;
import dev.elifian.avel.common.graph.AvelGraphEditResult;
import dev.elifian.avel.common.graph.AvelGraphEditor;
import dev.elifian.avel.common.graph.AvelGraphLiveEdits;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.program.AvelGraphProgram;
import dev.elifian.avel.common.runtime.program.AvelPendingVariant;
import dev.elifian.avel.common.runtime.program.AvelPrograms;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/**
 * Plans of a loaded pack over time: the base pipeline with every edit source on top, compiled into a plan, warmed up
 * while the previous plan keeps running, then swapped in at a frame start with what the previous plan carries over.
 *
 * <p>A shader whose program fails disables, through an edit of owner {@link #FAILED_OWNER}, every node that runs it,
 * and the pipeline is compiled again; the player sees the failure as a runtime problem.
 *
 * <p>The element set the walk draws changes the same way: the wanted set is warmed up while the drawn one keeps
 * drawing, so a step never meets a variant that has not linked. Render thread only.
 */
public final class AvelPlanLifecycle implements AutoCloseable {
    public static final String FAILED_OWNER = "avel:failed";
    /** Above every player, pack and mod edit: a node whose program can't run stays off whatever enables it. */
    public static final int FAILED_PRIORITY = Integer.MAX_VALUE;
    /** A program whose first draw takes longer than this stalls a frame on its own, which the log names. */
    private static final long SLOW_PRIME_MILLIS = 100L;

    /** How much of a pending plan's compiles a frame start may wait for. */
    public enum Budget {
        /** A slice that keeps the frame rate. */
        FRAME,
        /** A larger slice while the world-loading screen hides the frame. */
        LOADING_SCREEN,
        /** Everything at once. */
        ALL
    }

    private final ChaosGpuExecutor executor;
    private final AvelPrograms programs;
    private final AvelGraphEffects effects;
    private final AvelFrameResources frameResources;
    private final AvelFrameExecutor.Listener listener;
    private final Supplier<? extends Collection<AvelDrawKey>> drawKeys;
    private final Consumer<String> problems;
    private final AvelGraphLiveEdits liveEdits = new AvelGraphLiveEdits();
    private final Map<String, List<AvelGraphEdit>> editSources = new LinkedHashMap<>();
    private final Set<AvelGraphShader> failedShaders = new LinkedHashSet<>();
    /** Messages already shown; every compile finds the same failed nodes and rejected edits again. */
    private final Set<String> reported = new LinkedHashSet<>();
    private @Nullable AvelGraphPipeline base;
    private String dimension = "";
    /** The pipeline the pending or active plan was compiled from, with the problems of its edits; null before a compile. */
    private @Nullable AvelGraphEditResult edited;
    private List<AvelGraphEdit> failedDisables = List.of();
    private boolean isDirty;
    private @Nullable Pending pending;
    /** The pending plan's first draws, listed once its warmup is done; null before. */
    private @Nullable FirstDraws firstDraws;
    /** The first draws of the element set {@link #setWarmup} compiled, listed once it is done; null before. */
    private @Nullable FirstDraws setFirstDraws;
    private @Nullable AvelPlanInstance active;
    private @Nullable AvelPlanInstance retired;
    /** Programs only the retired instance draws. */
    private List<AvelGraphProgram> retiredPrograms = List.of();
    /** The element set the active plan has linked and draws. */
    private int drawnSet;
    /** The element set the frame selected last; a new plan is warmed up for it. */
    private int wantedSet;
    /** Warmup of the active plan for the wanted set, while it differs from the drawn one. */
    private @Nullable AvelShaderWarmup setWarmup;
    /** The swapped-in plan's warmup while its deferred compiles run, so a draw rarely waits for its variant. */
    private @Nullable AvelShaderWarmup deferredWarmup;

    /**
     * @param listener sees every step the walk of any plan runs, for the profiler and pass events
     * @param drawKeys draw keys scene draws are known to take, warmed up with each plan
     * @param problems shows a message to the player as a runtime problem of the pack
     */
    public AvelPlanLifecycle(ChaosGpuExecutor executor, AvelPrograms programs, AvelGraphEffects effects, AvelFrameResources frameResources, AvelFrameExecutor.Listener listener, Supplier<? extends Collection<AvelDrawKey>> drawKeys, Consumer<String> problems) {
        this.executor = executor;
        this.programs = programs;
        this.effects = effects;
        this.frameResources = frameResources;
        this.listener = listener;
        this.drawKeys = drawKeys;
        this.problems = problems;
    }

    /** Sets the pipeline a pack import or native load produced for a dimension; disables of failed programs stay. */
    public void load(AvelGraphPipeline base, String dimension) {
        this.base = base;
        this.dimension = dimension;
        this.isDirty = true;
    }

    /** Replaces the edits of one source, such as the built-in overlay, the player's saved edits or a mod's edits. */
    public void setEdits(String source, List<AvelGraphEdit> edits) {
        this.editSources.put(source, List.copyOf(edits));
        this.isDirty = true;
    }

    public @Nullable AvelGraphPipeline base() {
        return this.base;
    }

    public String dimension() {
        return this.dimension;
    }

    /** Edits by source, in the order they are applied. */
    public Map<String, List<AvelGraphEdit>> editSources() {
        return Collections.unmodifiableMap(this.editSources);
    }

    public @Nullable AvelGraphEditResult edited() {
        return this.edited;
    }

    /** The disables of failed programs the last compile applied, owned by {@link #FAILED_OWNER}. */
    public List<AvelGraphEdit> failedDisables() {
        return this.failedDisables;
    }

    public AvelGraphLiveEdits liveEdits() {
        return this.liveEdits;
    }

    /** Disables the nodes that run shader from the next compile on; called by the program registry once per failure. */
    public void programFailed(AvelGraphShader shader) {
        if (this.failedShaders.add(shader)) this.isDirty = true;
    }

    /**
     * Starts the frame: compiles again when anything changed, spends the budget on the pending plan's programs and
     * swaps it in once they are linked. Returns the instance to run this frame, or null before any plan has linked.
     */
    public @Nullable AvelPlanInstance beginFrame(Budget budget, long nowMillis) {
        if (this.active != null && this.liveEdits.beginFrame(this.active.plan(), nowMillis)) this.isDirty = true;
        if (this.isDirty && this.base != null) this.compile();
        if (this.pending != null) {
            this.compile(this.pending.warmup, budget);
            if (this.pending.warmup.isDone() && this.areEffectsReady(this.pending.plan) && !this.isDirty && this.primeFirstFrame(budget)) this.swap();
        } else if (this.deferredWarmup != null) {
            this.deferredWarmup.compileWithinFrameBudget();
            if (this.deferredWarmup.isComplete()) this.deferredWarmup = null;
        }
        if (this.active != null) this.liveEdits.writeParameters(this.active.plan(), this.active.state(), nowMillis);
        return this.active;
    }

    /** Closes the instance a swap replaced and the programs only it drew, one frame after their last use. */
    public void endFrame() {
        if (this.retired != null) this.retired.close();
        this.retired = null;
        for (AvelGraphProgram program : this.retiredPrograms) program.close();
        this.retiredPrograms = List.of();
    }

    public @Nullable AvelPlanInstance active() {
        return this.active;
    }

    /**
     * Asks for the element set the frame selected and returns the one the active plan draws this frame: wanted once its
     * variants have linked, the previously drawn set until then. While another plan is pending the set waits for its
     * swap: the registry already holds that plan's programs, not the active one's. Call after {@link #beginFrame} once
     * a plan runs.
     */
    public int elementSet(int wanted, Budget budget) {
        if (wanted != this.wantedSet) {
            this.wantedSet = wanted;
            this.cancelSetWarmup();
            if (wanted != this.drawnSet && this.pending == null) this.setWarmup = this.programs.warmup(this.active.plan(), this.drawKeys.get(), wanted);
        }
        if (this.setWarmup != null) {
            this.compile(this.setWarmup, budget);
            if (this.setWarmup.isDone()) {
                if (this.setFirstDraws == null) this.setFirstDraws = new FirstDraws(this.active.plan(), wanted);
                if (this.setFirstDraws.prime(budget)) {
                    this.setWarmup = null;
                    this.setFirstDraws = null;
                    this.drawnSet = wanted;
                }
            }
        }
        return this.drawnSet;
    }

    /** Reports whether a plan is compiling its programs, and how far. */
    public @Nullable AvelShaderWarmup pendingWarmup() {
        return this.pending == null ? null : this.pending.warmup;
    }

    @Override
    public void close() {
        if (this.pending != null) this.pending.warmup.cancelStarted();
        this.pending = null;
        this.cancelSetWarmup();
        this.cancelDeferredWarmup();
        this.endFrame();
        if (this.active != null) this.active.close();
        this.active = null;
    }

    /**
     * Returns a {@code Disable} edit of owner {@link #FAILED_OWNER} for every enabled node of pipeline whose fullscreen or
     * compute work runs one of the failed shaders. Scene draws are left alone: a draw class without a program falls back
     * to the host's own shader.
     */
    public static List<AvelGraphEdit> failedEdits(AvelGraphPipeline pipeline, Set<AvelGraphShader> failedShaders) {
        List<AvelGraphEdit> edits = new ArrayList<>();
        for (AvelGraphNode node : pipeline.nodes()) {
            AvelGraphShader shader = passShader(node.work());
            if (node.isEnabled() && shader != null && failedShaders.contains(shader)) edits.add(new AvelGraphEdit(FAILED_OWNER, FAILED_PRIORITY, new AvelGraphOperation.Disable(node.id())));
        }
        return edits;
    }

    private void compile() {
        this.isDirty = false;
        List<AvelGraphEdit> edits = new ArrayList<>();
        for (List<AvelGraphEdit> source : this.editSources.values()) edits.addAll(source);
        edits.addAll(this.liveEdits.edits());
        AvelGraphEditResult edited = AvelGraphEditor.apply(this.base, edits, this.dimension);
        List<AvelGraphEdit> disables = failedEdits(edited.pipeline(), this.failedShaders);
        if (!disables.isEmpty()) {
            this.reportDisabled(disables);
            edits.addAll(disables);
            edited = AvelGraphEditor.apply(this.base, edits, this.dimension);
        }
        this.edited = edited;
        this.failedDisables = disables;
        for (AvelGraphEditProblem problem : edited.problems()) this.report("Edit of " + problem.edit().owner() + " not applied: " + problem.message());
        AvelFramePlan plan = AvelGraphCompiler.compile(edited.pipeline(), this.dimension);
        if (this.pending != null) this.pending.warmup.cancelStarted();
        this.cancelDeferredWarmup();
        // The registry now holds the new plan's programs; the swap starts the set's warmup again for that plan.
        this.cancelSetWarmup();
        this.pending = new Pending(plan, edited.pipeline(), this.wantedSet, this.programs.warmup(plan, this.drawKeys.get(), this.wantedSet));
        this.firstDraws = null;
    }

    private boolean primeFirstFrame(Budget budget) {
        if (this.firstDraws == null) this.firstDraws = new FirstDraws(this.pending.plan, this.pending.elementSet);
        return this.firstDraws.prime(budget);
    }

    private void cancelSetWarmup() {
        if (this.setWarmup != null) this.setWarmup.cancelStarted();
        this.setWarmup = null;
        this.setFirstDraws = null;
    }

    private void cancelDeferredWarmup() {
        if (this.deferredWarmup != null) this.deferredWarmup.cancelStarted();
        this.deferredWarmup = null;
    }

    private void compile(AvelShaderWarmup warmup, Budget budget) {
        switch (budget) {
            case FRAME -> warmup.compileWithinFrameBudget();
            case LOADING_SCREEN -> warmup.compileWithinLoadingScreenBudget();
            case ALL -> warmup.compileAll();
        }
    }

    private boolean areEffectsReady(AvelFramePlan plan) {
        for (AvelPlanStep step : plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run) || !(run.node().work() instanceof AvelGraphWork.External external)) continue;
            AvelGraphEffect effect = this.effects.effect(external.effect());
            if (effect != null && !effect.isReady()) return false;
        }
        return true;
    }

    private void swap() {
        this.endFrame();
        Pending linked = this.pending;
        this.pending = null;
        this.firstDraws = null;
        AvelPlanInstance instance = new AvelPlanInstance(this.executor, linked.plan, linked.pipeline.views(), this.frameResources, this.programs::program, this.effects, this.listener, this.problems);
        if (this.active != null) {
            instance.continueFrom(this.active);
            this.retired = this.active;
        }
        this.active = instance;
        this.retiredPrograms = this.programs.takeSuperseded();
        if (!linked.warmup.isComplete()) this.deferredWarmup = linked.warmup;
        this.cancelSetWarmup();
        this.drawnSet = linked.elementSet;
        if (this.wantedSet != this.drawnSet) this.setWarmup = this.programs.warmup(linked.plan, this.drawKeys.get(), this.wantedSet);
    }

    private void reportDisabled(List<AvelGraphEdit> disables) {
        List<String> nodes = new ArrayList<>(disables.size());
        for (AvelGraphEdit edit : disables) nodes.add(((AvelGraphOperation.Disable) edit.operation()).node());
        this.report("Programs failed to compile; passes turned off: " + String.join(", ", nodes));
    }

    private void report(String message) {
        if (this.reported.add(message)) this.problems.accept(message);
    }

    private static @Nullable AvelGraphShader passShader(AvelGraphWork work) {
        if (work instanceof AvelGraphWork.Fullscreen fullscreen) return fullscreen.shader();
        if (work instanceof AvelGraphWork.Compute compute) return compute.shader();
        return null;
    }

    /** A compiled plan whose programs are still compiling for element set. */
    private record Pending(AvelFramePlan plan, AvelGraphPipeline pipeline, int elementSet, AvelShaderWarmup warmup) {
    }

    /**
     * The variants a plan draws as soon as it swaps in or switches element set, finished one a frame before that unless
     * the budget takes all: the driver finishes a program loaded from a binary inside its first draw, up to hundreds of
     * ms. A variant still compiling, such as one for a key first drawn after the warmup began, holds the swap or switch;
     * the plan and set drawn so far stay meanwhile.
     */
    private final class FirstDraws {
        private final List<AvelPendingVariant> variants;
        private int primed;

        FirstDraws(AvelFramePlan plan, int elementSet) {
            this.variants = AvelPlanLifecycle.this.programs.firstFrameVariants(plan, elementSet);
        }

        /** Finishes the next variants within the budget; true once none is left. */
        boolean prime(Budget budget) {
            while (this.primed < this.variants.size()) {
                AvelPendingVariant variant = this.variants.get(this.primed);
                if (budget != Budget.ALL && !variant.isCompiled()) return false;
                variant.finish();
                this.primed++;
                ChaosGpuPipeline pipeline = variant.pipeline();
                if (pipeline == null) continue;
                long start = System.nanoTime();
                boolean isPrimed = AvelPlanLifecycle.this.executor.prime(pipeline);
                long millis = (System.nanoTime() - start) / 1_000_000L;
                if (millis > SLOW_PRIME_MILLIS) Avel.LOGGER.info("Finishing program {} took {} ms on the render thread", pipeline.label(), millis);
                if (isPrimed && budget != Budget.ALL) return false;
            }
            return true;
        }
    }
}
