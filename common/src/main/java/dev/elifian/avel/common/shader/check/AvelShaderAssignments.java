package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tries the assignments of specialized options and the current dimension that a folded expression reads. The search is
 * depth-first over the names in the order folding asks for them: when a name runs out of values it is dropped with every
 * name asked after it, since a different earlier value may ask for different names. Only names folding reaches count, so
 * a condition {@code A && B} tries the values of B only where A holds.
 */
final class AvelShaderAssignments {
    static final int MAXIMUM = 4096;

    enum Outcome { FOUND, NONE, UNDECIDED }

    /**
     * What a name hangs on: {@code variable} is the name the search assigns, shared by names that depend on one choice, such
     * as every dimension on the current dimension; {@code values} holds the folded value of the name for each choice.
     */
    record Choice(SymbolId variable, List<? extends Expression> values) {
    }

    interface Space {
        /** The choice behind a specialized option or a dimension, null for any other name. */
        Choice choice(SymbolId id);

        /** The unfolded value of a constant, null for any other name. */
        Expression definition(SymbolId id);
    }

    interface Test {
        /** Returns true to end the search at this assignment. */
        boolean test(AvelShaderConstants.Lookup lookup);
    }

    private AvelShaderAssignments() {
    }

    /**
     * Runs {@code test} once per assignment until it returns true ({@link Outcome#FOUND}) or every assignment was tried
     * ({@link Outcome#NONE}). A name outside {@code space} or more than {@link #MAXIMUM} assignments give
     * {@link Outcome#UNDECIDED}.
     */
    static Outcome search(Space space, Test test) {
        List<SymbolId> order = new ArrayList<>();
        Map<SymbolId, Integer> picks = new HashMap<>();
        Map<SymbolId, Integer> sizes = new HashMap<>();
        boolean[] isDecided = {true};
        AvelShaderConstants.Lookup lookup = new AvelShaderConstants.Lookup() {
            @Override
            public Expression global(SymbolId id) {
                Choice choice = space.choice(id);
                if (choice == null) {
                    Expression definition = space.definition(id);
                    if (definition == null) isDecided[0] = false;
                    return definition == null ? null : AvelShaderConstants.fold(definition, this);
                }
                if (!picks.containsKey(choice.variable())) {
                    order.add(choice.variable());
                    picks.put(choice.variable(), 0);
                    sizes.put(choice.variable(), choice.values().size());
                }
                return choice.values().get(picks.get(choice.variable()));
            }

            @Override
            public Expression local(Local local) {
                return null;
            }
        };
        for (int assignment = 0; assignment < MAXIMUM; assignment++) {
            boolean isFound = test.test(lookup);
            if (!isDecided[0]) return Outcome.UNDECIDED;
            if (isFound) return Outcome.FOUND;
            while (!order.isEmpty()) {
                SymbolId last = order.get(order.size() - 1);
                int next = picks.get(last) + 1;
                if (next < sizes.get(last)) {
                    picks.put(last, next);
                    break;
                }
                order.remove(order.size() - 1);
                picks.remove(last);
            }
            if (order.isEmpty()) return Outcome.NONE;
        }
        return Outcome.UNDECIDED;
    }
}
