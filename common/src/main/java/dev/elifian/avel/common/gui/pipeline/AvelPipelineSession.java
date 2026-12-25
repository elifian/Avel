package dev.elifian.avel.common.gui.pipeline;

import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditProblem;
import dev.elifian.avel.common.graph.AvelGraphEditResult;
import dev.elifian.avel.common.graph.AvelGraphEditor;
import dev.elifian.avel.common.graph.AvelGraphException;
import dev.elifian.avel.common.graph.AvelGraphLifetime;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphParameter;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphPosition;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.edit.AvelPipelineEdits;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Links the player's stored edits of the running pack to its plan lifecycle while the editor is open. Render thread only.
 * Committed edits go to the lifecycle as the {@link AvelPipelineEdits#OWNER} source; live parameters also get a live edit
 * so a slider shows its value without a recompile.
 */
public final class AvelPipelineSession {
    private final AvelPlanLifecycle lifecycle;
    private final AvelPipelineEdits edits;
    private final String packName;
    private AvelGraphPipeline rebasedOn;

    private AvelPipelineSession(AvelPlanLifecycle lifecycle, AvelPipelineEdits edits, String packName) {
        this.lifecycle = lifecycle;
        this.edits = edits;
        this.packName = packName;
    }

    /** Opens the edits of the running pack, or returns null while no pack runs as a frame graph. */
    public static @Nullable AvelPipelineSession open() {
        AvelPlanLifecycle lifecycle = AvelWorld.runtime().plans();
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        String packName = manager.selectedPackName();
        AvelPack pack = manager.loadedPack();
        if (lifecycle == null || lifecycle.base() == null || packName == null || pack == null) return null;
        AvelPipelineEdits edits = AvelPipelineEdits.open(manager.configDirectory(), packName, pack.options().profile());
        AvelPipelineSession session = new AvelPipelineSession(lifecycle, edits, packName);
        session.sync();
        return session;
    }

    public AvelPipelineEdits edits() {
        return this.edits;
    }

    public String packName() {
        return this.packName;
    }

    public AvelGraphPipeline base() {
        return this.lifecycle.base();
    }

    public String dimension() {
        return this.lifecycle.dimension();
    }

    /** The pipeline with every source's edits from the last compile, the base before the first. */
    public AvelGraphPipeline edited() {
        AvelGraphEditResult edited = this.lifecycle.edited();
        return edited == null ? this.lifecycle.base() : edited.pipeline();
    }

    public @Nullable AvelPlanInstance active() {
        return this.lifecycle.active();
    }

    public List<AvelGraphEditProblem> problems() {
        AvelGraphEditResult edited = this.lifecycle.edited();
        return this.edits.problems(edited == null ? new AvelGraphEditResult(this.base(), List.of()) : edited);
    }

    /** Every edit applied to the pipeline that is not the player's, in the order they apply. */
    public List<AvelGraphEdit> others() {
        List<AvelGraphEdit> others = new ArrayList<>();
        for (Map.Entry<String, List<AvelGraphEdit>> source : this.lifecycle.editSources().entrySet()) {
            if (!source.getKey().equals(AvelPipelineEdits.OWNER)) others.addAll(source.getValue());
        }
        for (AvelGraphEdit edit : this.lifecycle.liveEdits().edits()) {
            if (!edit.owner().equals(AvelPipelineEdits.OWNER)) others.add(edit);
        }
        others.addAll(this.lifecycle.failedDisables());
        return others;
    }

    /** Rebases the edits after the pack reloaded and hands the lifecycle the applicable ones when they changed. */
    public void sync() {
        AvelGraphPipeline base = this.lifecycle.base();
        if (base != null && base != this.rebasedOn) {
            this.edits.rebase(base);
            this.rebasedOn = base;
        }
        List<AvelGraphEdit> applicable = this.edits.applicable();
        if (!applicable.equals(this.lifecycle.editSources().getOrDefault(AvelPipelineEdits.OWNER, List.of()))) this.lifecycle.setEdits(AvelPipelineEdits.OWNER, applicable);
    }

    public void put(AvelGraphOperation operation) {
        this.edits.put(operation, this.others());
        this.changed();
    }

    public void remove(String target) {
        this.edits.remove(target);
        this.changed();
    }

    public void resetNode(String node) {
        this.edits.resetNode(node);
        this.changed();
    }

    public void resetAll() {
        this.edits.resetAll();
        this.changed();
    }

    public void undo() {
        this.edits.undo();
        this.changed();
    }

    public void redo() {
        this.edits.redo();
        this.changed();
    }

    /** Shows value of a live parameter at once, before the edit is committed. */
    public void preview(AvelGraphParameter parameter, double value) {
        if (!parameter.isLive()) return;
        AvelGraphOperation.SetParameter set = new AvelGraphOperation.SetParameter(parameter.id(), value);
        AvelGraphEdit edit = new AvelGraphEdit(AvelPipelineEdits.OWNER, AvelPipelineEdits.priorityOver(set.target(), this.others()), set);
        this.lifecycle.liveEdits().put(edit, AvelGraphLifetime.PERMANENT, ChaosClock.millis());
    }

    /**
     * Whether moving node next to neighbor leaves every edit applying and the pipeline compiling, checked on the edits the
     * lifecycle applies with the player's earlier move of node replaced.
     */
    public boolean canMove(String node, AvelGraphOperation.Placement placement, String neighbor) {
        AvelGraphOperation.Move move = new AvelGraphOperation.Move(node, new AvelGraphPosition.Node(neighbor, placement));
        List<AvelGraphEdit> player = new ArrayList<>();
        for (AvelGraphEdit edit : this.edits.applicable()) {
            if (!edit.operation().target().equals(move.target())) player.add(edit);
        }
        AvelGraphEdit moveEdit = new AvelGraphEdit(AvelPipelineEdits.OWNER, AvelPipelineEdits.priorityOver(move.target(), this.others()), move);
        player.add(moveEdit);
        List<AvelGraphEdit> all = new ArrayList<>();
        for (Map.Entry<String, List<AvelGraphEdit>> source : this.lifecycle.editSources().entrySet()) {
            if (!source.getKey().equals(AvelPipelineEdits.OWNER)) all.addAll(source.getValue());
        }
        all.addAll(player);
        all.addAll(this.lifecycle.liveEdits().edits());
        all.addAll(this.lifecycle.failedDisables());
        try {
            AvelGraphEditResult result = AvelGraphEditor.apply(this.base(), all, this.dimension());
            for (AvelGraphEditProblem problem : result.problems()) {
                if (problem.edit().equals(moveEdit)) return false;
            }
            AvelGraphCompiler.compile(result.pipeline(), this.dimension());
            return true;
        } catch (AvelGraphException exception) {
            return false;
        }
    }

    /** Ends the live edits and saves the edits. */
    public void close() throws IOException {
        this.lifecycle.liveEdits().release(AvelPipelineEdits.OWNER, ChaosClock.millis());
        this.edits.save();
    }

    private void changed() {
        this.sync();
        long now = ChaosClock.millis();
        this.lifecycle.liveEdits().release(AvelPipelineEdits.OWNER, now);
        for (AvelGraphEdit edit : this.edits.applicable()) {
            if (!(edit.operation() instanceof AvelGraphOperation.SetParameter set)) continue;
            AvelGraphParameter parameter = this.base().parameter(set.parameter());
            if (parameter != null && parameter.isLive()) this.lifecycle.liveEdits().put(edit, AvelGraphLifetime.PERMANENT, now);
        }
    }
}
