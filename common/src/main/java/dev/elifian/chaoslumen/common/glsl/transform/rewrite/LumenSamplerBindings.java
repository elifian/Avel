package dev.elifian.chaoslumen.common.glsl.transform.rewrite;

import dev.elifian.chaoslumen.common.glsl.transform.LumenStageContext;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.ParsedStatement;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.StatementKind;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslTypes;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenTokenEdits;
import java.util.List;
import java.util.Map;

public final class LumenSamplerBindings {
    private static final String BINDING = "binding";
    private static final String STORAGE_QUALIFIER = "buffer";
    private static final String STORAGE_LAYOUT = "std430";
    private static final List<String> BLOCK_LAYOUTS = List.of(STORAGE_LAYOUT, "std140", "packed", "shared");
    private static final int NO_BINDING = -1;

    private LumenSamplerBindings() {
    }

    public static String bind(LumenStageContext stage, List<Token> tokens) {
        LumenTokenEdits edits = new LumenTokenEdits(tokens);
        Map<String, Integer> storageBuffers = stage.program().source().directives().storageBuffers();
        for (ParsedStatement parsed : LumenGlslDeclarations.parse(tokens)) {
            if (isUnboundOpaqueUniform(tokens, parsed)) {
                bindDeclaration(stage, edits, parsed);
            } else if (parsed.hasQualifier(STORAGE_QUALIFIER)) {
                bindStorageBlock(stage, edits, tokens, parsed, storageBuffers);
            }
        }
        return edits.render();
    }

    private static boolean isUnboundOpaqueUniform(List<Token> tokens, ParsedStatement parsed) {
        boolean isOpaqueUniform = parsed.kind() == StatementKind.DECLARATION && parsed.hasQualifier("uniform")
                && LumenGlslTypes.isOpaque(parsed.type());
        return isOpaqueUniform && (!parsed.hasLayout() || LumenGlslDeclarations.layoutIntegerValue(tokens,
                parsed.layoutFrom(), parsed.layoutTo(), BINDING) == NO_BINDING);
    }

    private static void bindDeclaration(LumenStageContext stage, LumenTokenEdits edits, ParsedStatement parsed) {
        if (parsed.declarators().size() != 1) {
            stage.fail("declare one sampler per statement so each gets its own binding");
            return;
        }
        int binding = stage.program().binding(parsed.declarators().get(0).name(), parsed.type());
        if (parsed.hasLayout()) {
            edits.insertBefore(parsed.layoutTo(), ", " + BINDING + " = " + binding);
        } else {
            edits.insertBefore(parsed.statement().significant().get(0), "layout(" + BINDING + " = " + binding + ") ");
        }
    }

    private static void bindStorageBlock(LumenStageContext stage, LumenTokenEdits edits, List<Token> tokens,
            ParsedStatement parsed, Map<String, Integer> storageBuffers) {
        String name = blockName(tokens, parsed);
        if (name == null) {
            return;
        }
        Integer binding = storageBuffers == null ? null : storageBuffers.get(name);
        if (binding == null) {
            stage.fail("buffer " + name + " is not in this pass's reads or writes");
            return;
        }
        if (!parsed.hasLayout()) {
            edits.insertBefore(parsed.statement().significant().get(0),
                    "layout(" + STORAGE_LAYOUT + ", " + BINDING + " = " + binding + ") ");
            return;
        }
        if (LumenGlslDeclarations.layoutIntegerValue(tokens, parsed.layoutFrom(), parsed.layoutTo(), BINDING)
                != NO_BINDING) {
            stage.fail("buffer " + name + " sets its own binding; leave it out, ChaosLumen assigns it");
            return;
        }
        boolean namesBlockLayout = BLOCK_LAYOUTS.stream().anyMatch(layout -> LumenGlslDeclarations
                .layoutContains(tokens, parsed.layoutFrom(), parsed.layoutTo(), layout));
        String blockLayout = namesBlockLayout ? "" : ", " + STORAGE_LAYOUT;
        edits.insertBefore(parsed.layoutTo(), blockLayout + ", " + BINDING + " = " + binding);
    }

    private static String blockName(List<Token> tokens, ParsedStatement parsed) {
        List<Integer> significant = parsed.statement().significant();
        for (int i = 1; i < significant.size(); i++) {
            if (tokens.get(significant.get(i)).isPunctuation("{")) {
                return tokens.get(significant.get(i - 1)).text();
            }
        }
        return null;
    }
}
