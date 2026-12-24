package dev.elifian.avel.common.graph;

import java.util.ArrayList;
import java.util.List;

/**
 * Edits mods make at runtime, each with a lifetime. Edits of live parameters blend into the plan state every frame
 * by weight, in ascending precedence (priority, then age), so the newest of the highest priority lands last; numeric
 * values blend, toggles and whole numbers switch while the weight is above zero. Every other edit is structural: it
 * counts while its weight is above zero and a change of that set bumps {@link #generation()}, telling the owner to
 * re-apply {@link #edits()} and recompile.
 *
 * <p>Owned by the render thread. {@link #beginFrame} and {@link #writeParameters} allocate only when the structural
 * set changes.
 */
public final class AvelGraphLiveEdits {
    private final List<Entry> entries = new ArrayList<>();
    private List<AvelGraphEdit> structural = List.of();
    private long nextSequence;
    private long generation;
    private boolean isDirty;

    private static final class Entry {
        private final AvelGraphEdit edit;
        private final AvelGraphLifetime lifetime;
        private final long start;
        private final long sequence;
        private boolean isReleased;
        private long releasedAt;
        private boolean isActive;

        private Entry(AvelGraphEdit edit, AvelGraphLifetime lifetime, long start, long sequence) {
            this.edit = edit;
            this.lifetime = lifetime;
            this.start = start;
            this.sequence = sequence;
        }

        private float weight(long now) {
            return this.lifetime.weight(this.start, this.isReleased, this.releasedAt, now);
        }

        private boolean precedes(Entry other) {
            if (this.edit.priority() != other.edit.priority()) return this.edit.priority() < other.edit.priority();
            return this.sequence < other.sequence;
        }
    }

    /** Starts edit at now, replacing the owner's earlier edit of the same target. */
    public void put(AvelGraphEdit edit, AvelGraphLifetime lifetime, long nowMillis) {
        String target = edit.operation().target();
        for (int i = this.entries.size() - 1; i >= 0; i--) {
            Entry entry = this.entries.get(i);
            if (entry.edit.owner().equals(edit.owner()) && entry.edit.operation().target().equals(target)) {
                this.entries.remove(i);
                this.isDirty |= entry.isActive;
            }
        }
        Entry added = new Entry(edit, lifetime, nowMillis, this.nextSequence++);
        int index = this.entries.size();
        while (index > 0 && added.precedes(this.entries.get(index - 1))) index--;
        this.entries.add(index, added);
    }

    /** Starts the fade-out of every edit of owner. */
    public void release(String owner, long nowMillis) {
        for (Entry entry : this.entries) {
            if (!entry.edit.owner().equals(owner) || entry.isReleased) continue;
            entry.isReleased = true;
            entry.releasedAt = nowMillis;
        }
    }

    /**
     * Drops ended edits and updates the structural set for this frame.
     *
     * @param plan the current plan; it tells which parameters are live
     * @return whether the structural set changed
     */
    public boolean beginFrame(AvelFramePlan plan, long nowMillis) {
        boolean isChanged = this.isDirty;
        this.isDirty = false;
        for (int i = this.entries.size() - 1; i >= 0; i--) {
            Entry entry = this.entries.get(i);
            boolean hasEnded = nowMillis >= entry.lifetime.end(entry.start, entry.isReleased, entry.releasedAt);
            if (hasEnded) {
                isChanged |= entry.isActive;
                this.entries.remove(i);
                continue;
            }
            boolean isActive = !isLiveParameter(plan, entry.edit) && entry.weight(nowMillis) > 0.0f;
            isChanged |= isActive != entry.isActive;
            entry.isActive = isActive;
        }
        if (!isChanged) return false;
        List<AvelGraphEdit> edits = new ArrayList<>();
        for (Entry entry : this.entries) {
            if (entry.isActive) edits.add(entry.edit);
        }
        this.structural = List.copyOf(edits);
        this.generation++;
        return true;
    }

    /** Writes the blended live parameter values of now into state, starting from the plan's values. */
    public void writeParameters(AvelFramePlan plan, AvelPlanState state, long nowMillis) {
        float[] values = state.parameters();
        List<AvelGraphParameter> parameters = plan.parameters();
        for (int i = 0; i < values.length; i++) values[i] = (float) parameters.get(i).value();
        for (int i = 0; i < this.entries.size(); i++) {
            Entry entry = this.entries.get(i);
            if (!(entry.edit.operation() instanceof AvelGraphOperation.SetParameter set)) continue;
            int index = plan.parameterIndex(set.parameter());
            if (index < 0) continue;
            float weight = entry.weight(nowMillis);
            if (weight <= 0.0f) continue;
            AvelGraphParameter parameter = parameters.get(index);
            float target = (float) Math.max(parameter.minimum(), Math.min(parameter.maximum(), set.value()));
            if (parameter.type() == AvelGraphParameter.Type.FLOAT) values[index] += (target - values[index]) * weight;
            else values[index] = target;
        }
    }

    /** Structural edits active since the last {@link #beginFrame}, in ascending precedence. */
    public List<AvelGraphEdit> edits() {
        return this.structural;
    }

    public long generation() {
        return this.generation;
    }

    private static boolean isLiveParameter(AvelFramePlan plan, AvelGraphEdit edit) {
        return edit.operation() instanceof AvelGraphOperation.SetParameter set && plan.parameterIndex(set.parameter()) >= 0;
    }
}
