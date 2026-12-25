package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.runtime.program.AvelGraphProgram;
import dev.elifian.avel.common.runtime.texture.target.AvelGraphTextures;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * One compiled plan bound to the GPU: its state, textures, binding, recorder and walk. Built once the plan's programs
 * are linked; nothing is allocated until the first resize of its textures.
 *
 * <p>Render thread only. Owns the textures, the binding and the recorder; programs, effects and frame resources are
 * shared by every instance and stay with their owners.
 */
public final class AvelPlanInstance implements AutoCloseable {
    private final AvelFramePlan plan;
    private final AvelPlanState state;
    private final AvelGraphTextures textures;
    private final AvelPlanBinding binding;
    private final AvelPassRecorder recorder;
    private final AvelFrameExecutor walk;

    /** @param views views of the pipeline the plan was compiled from */
    public AvelPlanInstance(ChaosGpuExecutor executor, AvelFramePlan plan, List<AvelGraphView> views, AvelFrameResources frameResources, Function<AvelGraphShader, AvelGraphProgram> programs, AvelGraphEffects effects, AvelFrameExecutor.Listener listener, Consumer<String> problems) {
        this.plan = plan;
        this.state = plan.newState();
        this.textures = new AvelGraphTextures(executor, plan, problems);
        this.binding = new AvelPlanBinding(plan, views, this.textures, frameResources, programs, effects, executor, problems);
        this.recorder = new AvelPassRecorder(executor, this.binding, this.state, this.textures, frameResources);
        this.walk = new AvelFrameExecutor(plan, this.state, this.recorder, listener);
    }

    /**
     * Takes over what the replaced instance's plan carries into this one: textures of kept resources, pair sides and the
     * history position. Called before this instance's first frame; previous is closed afterwards.
     */
    public void continueFrom(AvelPlanInstance previous) {
        AvelPlanCarryOver carryOver = AvelPlanCarryOver.between(previous.plan, this.plan);
        this.textures.adopt(previous.textures, carryOver.previousTextures());
        this.state.continueFrom(previous.state, carryOver.previousResources());
    }

    public AvelFramePlan plan() {
        return this.plan;
    }

    public AvelPlanState state() {
        return this.state;
    }

    public AvelGraphTextures textures() {
        return this.textures;
    }

    public AvelBoundPlan binding() {
        return this.binding;
    }

    public AvelPassRecorder recorder() {
        return this.recorder;
    }

    public AvelFrameExecutor walk() {
        return this.walk;
    }

    /** Sets a plan flag by name for this frame; a flag the plan never reads is ignored. */
    public void setFlag(String name, boolean value) {
        int index = this.plan.flagIndex(name);
        if (index >= 0) this.state.setFlag(index, value);
    }

    @Override
    public void close() {
        this.recorder.close();
        this.binding.close();
        this.textures.close();
    }
}
