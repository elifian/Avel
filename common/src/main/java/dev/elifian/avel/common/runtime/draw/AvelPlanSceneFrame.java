package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanSegment;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.runtime.frame.AvelFrameState;
import dev.elifian.avel.common.runtime.graph.AvelBoundPlan;
import dev.elifian.avel.common.runtime.graph.AvelDrawBinding;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelFrameExecutor;
import dev.elifian.avel.common.runtime.graph.AvelHostBatch;
import dev.elifian.avel.common.runtime.graph.AvelPassRecorder;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;

/** The frame of one bound plan as scene draws see it: lookups by segment or running scene step, barriers and slots. */
public final class AvelPlanSceneFrame implements AvelGraphSceneDraws.Frame {
    private static final int NONE = -1;

    private final ChaosGpuExecutor executor;
    private final AvelBoundPlan plan;
    private final AvelFrameExecutor frameExecutor;
    private final AvelPassRecorder recorder;
    private final AvelDrawUniforms drawUniforms;
    private final BooleanSupplier isDrawingGeometry;
    private final AvelFrameState frameState;
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    /** Classes each step draws as bits by geometry ordinal; zero for steps that are no scene draw. */
    private final long[] stepClasses;
    /** Segment member step drawing each class, by geometry ordinal, or -1. */
    private final int[] memberSteps = new int[AvelGraphGeometry.values().length];

    /** @param isDrawingGeometry whether world geometry is drawing inside a pack frame now */
    public AvelPlanSceneFrame(ChaosGpuExecutor executor, AvelBoundPlan plan, AvelFrameExecutor frameExecutor, AvelPassRecorder recorder, AvelDrawUniforms drawUniforms, BooleanSupplier isDrawingGeometry, AvelFrameState frameState) {
        this.executor = executor;
        this.plan = plan;
        this.frameExecutor = frameExecutor;
        this.recorder = recorder;
        this.drawUniforms = drawUniforms;
        this.isDrawingGeometry = isDrawingGeometry;
        this.frameState = frameState;
        this.stepClasses = stepClasses(plan.plan());
        Arrays.fill(this.memberSteps, NONE);
        for (AvelGraphAnchor anchor : AvelGraphAnchor.values()) {
            AvelPlanSegment segment = plan.plan().segment(anchor);
            for (int step = segment.end() - 1; step >= segment.first(); step--) {
                for (AvelGraphGeometry geometry : AvelGraphGeometry.values()) {
                    if (geometry.anchor() == anchor && draws(this.stepClasses[step], geometry)) this.memberSteps[geometry.ordinal()] = step;
                }
            }
        }
    }

    @Override
    public boolean isDrawingGeometry() {
        return this.isDrawingGeometry.getAsBoolean();
    }

    @Override
    public int sceneStep() {
        return this.recorder.sceneStep();
    }

    /** Free scene steps (shadow, custom views) draw their own view whole; only segment draws sit in a region window. */
    @Override
    public int @Nullable [] window() {
        return this.recorder.sceneStep() == NONE ? this.frameState.regionRect() : null;
    }

    @Override
    public boolean drawsClass(int sceneStep, AvelGraphGeometry geometry) {
        if (sceneStep != NONE) return draws(this.stepClasses[sceneStep], geometry);
        int member = this.memberSteps[geometry.ordinal()];
        return member != NONE && this.frameExecutor.isActive(member);
    }

    @Override
    public @Nullable AvelDrawBinding lookup(int sceneStep, AvelDrawKey key) {
        int elementSet = this.recorder.elementSet();
        AvelDrawBinding binding = sceneStep == NONE ? this.plan.segmentDraw(key.geometry().anchor(), key, elementSet) : this.plan.stepDraw(sceneStep, key, elementSet);
        return binding != null && this.frameExecutor.isActive(binding.step()) ? binding : null;
    }

    @Override
    public void beforeBatch(int step) {
        this.frameExecutor.beforeBatch(step);
    }

    @Override
    public ChaosGpuRenderTarget attach(ChaosGpuRenderPass pass, AvelDrawBinding binding, @Nullable ChaosGpuTexture depth) {
        return this.recorder.attach(pass, binding, depth);
    }

    @Override
    public void bind(ChaosGpuRenderPass pass, AvelDrawBinding binding, AvelHostBatch batch) {
        this.recorder.bind(pass, binding.step(), binding.slots(), batch);
    }

    @Override
    public void captureHostState() {
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.TEXTURE_UNIT | ChaosGpuHostState.RENDER_STATE);
    }

    @Override
    public void restoreHostState() {
        this.executor.restoreHostState(this.hostState);
    }

    @Override
    public void writeDrawFlags(int flags) {
        this.drawUniforms.writeDrawFlags(flags);
    }

    @Override
    public void writeMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.drawUniforms.writeDrawMatrices(modelView, projection);
    }

    private static boolean draws(long classes, AvelGraphGeometry geometry) {
        return (classes & 1L << geometry.ordinal()) != 0;
    }

    private static long[] stepClasses(AvelFramePlan plan) {
        List<AvelPlanStep> steps = plan.steps();
        long[] classes = new long[steps.size()];
        for (int step = 0; step < steps.size(); step++) {
            if (!(steps.get(step) instanceof AvelPlanStep.Run run) || !(run.node().work() instanceof AvelGraphWork.SceneDraw scene)) continue;
            for (AvelGraphGeometry geometry : scene.filter().geometry()) classes[step] |= 1L << geometry.ordinal();
        }
        return classes;
    }
}
