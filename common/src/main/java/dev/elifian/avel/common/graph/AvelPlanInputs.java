package dev.elifian.avel.common.graph;

/** Per-frame values the runtime conditions of a plan test. */
public interface AvelPlanInputs {
    /** Value of the host flag at {@link AvelFramePlan#flags()} index. */
    boolean flag(int index);

    /** Value of the live parameter at {@link AvelFramePlan#parameters()} index. */
    float parameter(int index);
}
