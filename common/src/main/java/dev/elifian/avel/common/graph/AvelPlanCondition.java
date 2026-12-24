package dev.elifian.avel.common.graph;

import java.util.List;

/** Runtime condition of a step with names resolved to input indices, so a test allocates nothing. */
public sealed interface AvelPlanCondition permits AvelPlanCondition.Always, AvelPlanCondition.Flag, AvelPlanCondition.Parameter, AvelPlanCondition.Not, AvelPlanCondition.All, AvelPlanCondition.Any {
    Always ALWAYS = new Always();

    boolean test(AvelPlanInputs inputs);

    record Always() implements AvelPlanCondition {
        @Override
        public boolean test(AvelPlanInputs inputs) {
            return true;
        }
    }

    record Flag(int index) implements AvelPlanCondition {
        @Override
        public boolean test(AvelPlanInputs inputs) {
            return inputs.flag(this.index);
        }
    }

    record Parameter(int index) implements AvelPlanCondition {
        @Override
        public boolean test(AvelPlanInputs inputs) {
            return inputs.parameter(this.index) != 0.0f;
        }
    }

    record Not(AvelPlanCondition operand) implements AvelPlanCondition {
        @Override
        public boolean test(AvelPlanInputs inputs) {
            return !this.operand.test(inputs);
        }
    }

    record All(List<AvelPlanCondition> operands) implements AvelPlanCondition {
        public All {
            operands = List.copyOf(operands);
        }

        @Override
        public boolean test(AvelPlanInputs inputs) {
            for (int i = 0; i < this.operands.size(); i++) {
                if (!this.operands.get(i).test(inputs)) return false;
            }
            return true;
        }
    }

    record Any(List<AvelPlanCondition> operands) implements AvelPlanCondition {
        public Any {
            operands = List.copyOf(operands);
        }

        @Override
        public boolean test(AvelPlanInputs inputs) {
            for (int i = 0; i < this.operands.size(); i++) {
                if (this.operands.get(i).test(inputs)) return true;
            }
            return false;
        }
    }
}
