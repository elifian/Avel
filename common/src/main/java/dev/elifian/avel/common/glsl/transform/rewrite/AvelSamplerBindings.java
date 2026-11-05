package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.glsl.transform.parse.AvelTokenEdits;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelSamplerBindings {
    private static final String BINDING = "binding";
    private static final String STORAGE_QUALIFIER = "buffer";
    private static final String STORAGE_LAYOUT = "std430";
    private static final List<String> BLOCK_LAYOUTS = List.of(STORAGE_LAYOUT, "std140", "packed", "shared");
    private static final int NO_BINDING = -1;

    private AvelSamplerBindings() {
    }

    public static String bind(AvelStageContext stage, List<Token> tokens) {
        AvelTokenEdits edits = new AvelTokenEdits(tokens);
        Map<String, Integer> storageBuffers = stage.program().source().directives().storageBuffers();
        Set<String> layoutStorageBlocks = layoutStorageBlocks(stage);
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(tokens)) {
            if (isUnboundOpaqueUniform(tokens, parsed)) {
                bindDeclaration(stage, edits, parsed);
            } else if (parsed.hasQualifier(STORAGE_QUALIFIER) && !layoutStorageBlocks.contains(blockName(tokens, parsed))) {
                bindStorageBlock(stage, edits, tokens, parsed, storageBuffers);
            }
        }
        return edits.render();
    }

    private static Set<String> layoutStorageBlocks(AvelStageContext stage) {
        AvelVertexLayout layout = stage.program().context().vertexLayout();
        if (!stage.isVertex() || layout == null || !layout.prelude().contains(STORAGE_QUALIFIER)) return Set.of();
        List<Token> tokens = AvelGlslLexer.tokenize(layout.prelude());
        Set<String> names = new HashSet<>();
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(tokens)) {
            if (parsed.hasQualifier(STORAGE_QUALIFIER)) names.add(blockName(tokens, parsed));
        }
        return names;
    }

    private static boolean isUnboundOpaqueUniform(List<Token> tokens, ParsedStatement parsed) {
        boolean isOpaqueUniform = parsed.kind() == StatementKind.DECLARATION && parsed.hasQualifier("uniform") && AvelGlslTypes.isOpaque(parsed.type());
        return isOpaqueUniform && (!parsed.hasLayout() || AvelGlslDeclarations.layoutIntegerValue(tokens, parsed.layoutFrom(), parsed.layoutTo(), BINDING) == NO_BINDING);
    }

    private static void bindDeclaration(AvelStageContext stage, AvelTokenEdits edits, ParsedStatement parsed) {
        if (parsed.declarators().size() != 1) {
            stage.fail("declare one sampler per statement so each gets its own binding");
            return;
        }
        int binding = stage.program().binding(parsed.declarators().get(0).name(), parsed.type());
        if (parsed.hasLayout()) edits.insertBefore(parsed.layoutTo(), ", " + BINDING + " = " + binding);
        else edits.insertBefore(parsed.statement().significant().get(0), "layout(" + BINDING + " = " + binding + ") ");
    }

    private static void bindStorageBlock(AvelStageContext stage, AvelTokenEdits edits, List<Token> tokens, ParsedStatement parsed, Map<String, Integer> storageBuffers) {
        String name = blockName(tokens, parsed);
        if (name == null) return;
        Integer binding = storageBuffers == null ? null : storageBuffers.get(name);
        if (binding == null) {
            stage.fail("buffer " + name + " is not in this pass's reads or writes");
            return;
        }
        if (!parsed.hasLayout()) {
            edits.insertBefore(parsed.statement().significant().get(0), "layout(" + STORAGE_LAYOUT + ", " + BINDING + " = " + binding + ") ");
            return;
        }
        if (AvelGlslDeclarations.layoutIntegerValue(tokens, parsed.layoutFrom(), parsed.layoutTo(), BINDING) != NO_BINDING) {
            stage.fail("buffer " + name + " sets its own binding; leave it out, Avel assigns it");
            return;
        }
        boolean namesBlockLayout = BLOCK_LAYOUTS.stream().anyMatch(layout -> AvelGlslDeclarations.layoutContains(tokens, parsed.layoutFrom(), parsed.layoutTo(), layout));
        String blockLayout = namesBlockLayout ? "" : ", " + STORAGE_LAYOUT;
        edits.insertBefore(parsed.layoutTo(), blockLayout + ", " + BINDING + " = " + binding);
    }

    private static String blockName(List<Token> tokens, ParsedStatement parsed) {
        List<Integer> significant = parsed.statement().significant();
        for (int i = 1; i < significant.size(); i++) {
            if (tokens.get(significant.get(i)).isPunctuation("{")) return tokens.get(significant.get(i - 1)).text();
        }
        return null;
    }
}
