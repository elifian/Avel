package dev.elifian.avel.common.graph;

import java.util.List;

/**
 * When an enabled node runs. Non-live parameters and the dimension fold while compiling; host flags and live
 * parameters stay as a runtime test of the plan.
 */
public sealed interface AvelGraphCondition permits AvelGraphCondition.Always, AvelGraphCondition.Never, AvelGraphCondition.Flag, AvelGraphCondition.Parameter, AvelGraphCondition.Dimension, AvelGraphCondition.Not, AvelGraphCondition.All, AvelGraphCondition.Any {
    Always ALWAYS = new Always();
    Never NEVER = new Never();

    record Always() implements AvelGraphCondition {
    }

    record Never() implements AvelGraphCondition {
    }

    /** Host state set per frame, such as whether the shadow cadence renders this frame. */
    record Flag(String name) implements AvelGraphCondition {
    }

    /** True while the parameter is not zero. */
    record Parameter(String id) implements AvelGraphCondition {
    }

    /** True in the dimension with this id. */
    record Dimension(String id) implements AvelGraphCondition {
    }

    record Not(AvelGraphCondition operand) implements AvelGraphCondition {
    }

    record All(List<AvelGraphCondition> operands) implements AvelGraphCondition {
        public All {
            operands = List.copyOf(operands);
        }
    }

    record Any(List<AvelGraphCondition> operands) implements AvelGraphCondition {
        public Any {
            operands = List.copyOf(operands);
        }
    }
}
