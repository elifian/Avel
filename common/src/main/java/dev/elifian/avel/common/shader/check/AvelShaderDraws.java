package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.shader.check.AvelShaderSession.PlacedPass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dimension;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.PassKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds geometry classes two scene passes of one view both draw in some pack configuration. Every assignment of the
 * specialized options and the current dimension the two {@code when} conditions read is tried, up to
 * {@link AvelShaderAssignments#MAXIMUM}. Pairs whose conditions read a live option or need more assignments are left to the graph
 * loader, which reports the same message after folding.
 */
final class AvelShaderDraws implements AvelShaderAssignments.Space {
    /* The current dimension, chosen like an option among the ids the dimensions name plus one no dimension names. */
    private static final SymbolId WORLD = new SymbolId("", "dimension");

    private final Map<SymbolId, List<Literal>> choices = new HashMap<>();
    private final Map<SymbolId, List<Literal>> dimensionTruths = new HashMap<>();
    private final Map<SymbolId, Integer> materialIds;

    private AvelShaderDraws(Map<String, AvelShaderModule> modules) {
        this.materialIds = AvelShaderMaterials.ids(modules.values());
        List<Dimension> dimensions = new ArrayList<>();
        Set<String> worlds = new LinkedHashSet<>();
        for (AvelShaderModule module : modules.values()) {
            for (Option option : module.options()) {
                if (option.isLive()) continue;
                this.choices.put(option.id(), option.values().isEmpty() ? List.of(new Literal(AvelShaderType.BOOL, 0, option.location()), new Literal(AvelShaderType.BOOL, 1, option.location())) : option.values());
            }
            dimensions.addAll(module.dimensions());
            for (Dimension dimension : module.dimensions()) worlds.addAll(dimension.ids());
        }
        worlds.remove("*");
        worlds.add("*");
        // Not named dimension: the 26.3 remap rewrites dimension.location() to Mojang's identifier().
        for (Dimension declared : dimensions) {
            List<Literal> truths = new ArrayList<>();
            for (String world : worlds) truths.add(new Literal(AvelShaderType.BOOL, declared.ids().contains(world) ? 1 : 0, declared.location()));
            this.dimensionTruths.put(declared.id(), truths);
        }
    }

    static void check(Map<String, AvelShaderModule> modules, List<PlacedPass> pipeline, List<AvelShaderProblem> problems) {
        AvelShaderDraws draws = null;
        for (int i = 0; i < pipeline.size(); i++) {
            Pass first = pipeline.get(i).pass();
            if (first.kind() != PassKind.SCENE || first.geometry().isEmpty()) continue;
            for (int j = i + 1; j < pipeline.size(); j++) {
                Pass later = pipeline.get(j).pass();
                if (later.kind() != PassKind.SCENE || !later.view().equals(first.view())) continue;
                Set<AvelGraphGeometry> shared = EnumSet.noneOf(AvelGraphGeometry.class);
                shared.addAll(first.geometry());
                shared.retainAll(later.geometry());
                if (shared.isEmpty()) continue;
                if (draws == null) draws = new AvelShaderDraws(modules);
                if (!draws.mayRunTogether(first.condition(), later.condition())) continue;
                for (AvelGraphGeometry geometry : shared) problems.add(new AvelShaderProblem(later.location(), "passes " + first.name() + " and " + later.name() + " both draw " + geometry.name().toLowerCase(Locale.ROOT) + " in view " + later.view() + "; give one of them a when(...) that excludes the other"));
            }
        }
    }

    private boolean mayRunTogether(Expression first, Expression second) {
        return AvelShaderAssignments.search(this, lookup -> isTrue(first, lookup) && isTrue(second, lookup)) == AvelShaderAssignments.Outcome.FOUND;
    }

    @Override
    public AvelShaderAssignments.Choice choice(SymbolId id) {
        List<Literal> truths = this.dimensionTruths.get(id);
        if (truths != null) return new AvelShaderAssignments.Choice(WORLD, truths);
        List<Literal> values = this.choices.get(id);
        return values == null ? null : new AvelShaderAssignments.Choice(id, values);
    }

    @Override
    public Expression definition(SymbolId id) {
        Integer material = this.materialIds.get(id);
        return material == null ? null : new Literal(AvelShaderType.INT, material, null);
    }

    private static boolean isTrue(Expression condition, AvelShaderConstants.Lookup lookup) {
        if (condition == null) return true;
        return AvelShaderConstants.fold(condition, lookup) instanceof Literal literal && literal.booleanValue();
    }
}
