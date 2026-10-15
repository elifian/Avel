package dev.elifian.chaoslumen.common.glsl.transform.rewrite;

import dev.elifian.chaoslumen.common.glsl.transform.LumenProgramState;
import dev.elifian.chaoslumen.common.glsl.transform.LumenStageContext;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.Declarator;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.ParsedStatement;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.StatementKind;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslTypes;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenTokenEdits;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

final class LumenLayoutAdapter {
    private static final String LAYOUT_KEYWORD = "layout";
    private static final String BINDING_KEY = "binding";
    private static final String LOCATION_KEY = "location";
    private static final String STORAGE_BUFFER_LAYOUT = "std430";

    private final LumenStageContext stage;
    private final LumenTokenEdits edits;
    private final LumenProgramState program;

    LumenLayoutAdapter(LumenStageContext stage) {
        this.stage = stage;
        this.edits = stage.edits();
        this.program = stage.program();
    }

    void adaptToGpu(ParsedStatement parsed) {
        if (needsVersion430(parsed)) {
            this.stage.requireVersion430();
            return;
        }
        if (!parsed.hasLayout()) {
            return;
        }
        Set<String> droppedKeys = new HashSet<>();
        if (layoutContains(parsed, BINDING_KEY)) {
            adaptBinding(parsed, droppedKeys);
        }
        if (layoutContains(parsed, LOCATION_KEY) && !this.program.supportsExplicitLocations()) {
            droppedKeys.add(LOCATION_KEY);
            warnAboutDroppedLocation(parsed);
        }
        if (!droppedKeys.isEmpty()) {
            removeLayoutKeys(parsed, droppedKeys);
        }
    }

    private boolean needsVersion430(ParsedStatement parsed) {
        if (parsed.hasQualifier("buffer") || parsed.hasQualifier("shared")) {
            return true;
        }
        return parsed.hasLayout() && layoutContains(parsed, STORAGE_BUFFER_LAYOUT);
    }

    private void adaptBinding(ParsedStatement parsed, Set<String> droppedKeys) {
        if (this.program.supportsVersion430()) {
            this.stage.requireVersion430();
            return;
        }
        droppedKeys.add(BINDING_KEY);
        if (!isSamplerUniform(parsed)) {
            this.stage.warn("layout(binding) dropped from " + declaredNames(parsed) + ": GLSL "
                    + this.program.maxGlslVersion() + " has no binding layouts");
        }
    }

    private void warnAboutDroppedLocation(ParsedStatement parsed) {
        boolean isFragmentOutput = this.stage.isFragment() && parsed.hasQualifier("out");
        boolean isVertexAttribute = this.stage.isVertex() && parsed.hasQualifier("in");
        if (!isFragmentOutput && !isVertexAttribute) {
            this.stage.warn("layout(location) dropped from " + declaredNames(parsed) + ": GLSL "
                    + this.program.maxGlslVersion() + " has no explicit locations; matched by name");
        }
    }

    private static boolean isSamplerUniform(ParsedStatement parsed) {
        return parsed.kind() == StatementKind.DECLARATION && parsed.hasQualifier("uniform")
                && LumenGlslTypes.isOpaque(parsed.type());
    }

    private static String declaredNames(ParsedStatement parsed) {
        if (parsed.declarators().isEmpty()) {
            return parsed.type().isEmpty() ? "a declaration" : parsed.type();
        }
        StringJoiner names = new StringJoiner(", ");
        for (Declarator declarator : parsed.declarators()) {
            names.add(declarator.name());
        }
        return names.toString();
    }

    private boolean layoutContains(ParsedStatement parsed, String identifier) {
        return LumenGlslDeclarations.layoutContains(this.edits.tokens(), parsed.layoutFrom(), parsed.layoutTo(),
                identifier);
    }

    private void removeLayoutKeys(ParsedStatement parsed, Set<String> droppedKeys) {
        int index = parsed.layoutFrom();
        while (index <= parsed.layoutTo()) {
            int open = this.edits.nextSignificant(index + 1);
            boolean isLayoutQualifier = this.edits.token(index).isIdentifier(LAYOUT_KEYWORD)
                    && this.edits.token(open).isPunctuation("(");
            if (!isLayoutQualifier) {
                index++;
                continue;
            }
            int close = this.edits.matchingClose(open);
            rewriteLayoutQualifier(index, open, close, droppedKeys);
            index = close + 1;
        }
    }

    private void rewriteLayoutQualifier(int keyword, int open, int close, Set<String> droppedKeys) {
        List<LayoutItem> items = layoutItems(open, close);
        StringJoiner keptItems = new StringJoiner(", ", LAYOUT_KEYWORD + "(", ")");
        int keptCount = 0;
        for (LayoutItem item : items) {
            if (!droppedKeys.contains(item.key())) {
                keptItems.add(item.text());
                keptCount++;
            }
        }
        if (keptCount == items.size()) {
            return;
        }
        this.edits.replaceKeepingLineCount(keyword, close, keptCount == 0 ? "" : keptItems.toString());
    }

    private List<LayoutItem> layoutItems(int open, int close) {
        List<LayoutItem> items = new ArrayList<>();
        int depth = 0;
        int itemFrom = open + 1;
        for (int i = open + 1; i < close; i++) {
            Token token = this.edits.token(i);
            if (token.isPunctuation("(")) {
                depth++;
            } else if (token.isPunctuation(")")) {
                depth--;
            } else if (depth == 0 && token.isPunctuation(",")) {
                items.add(layoutItem(itemFrom, i));
                itemFrom = i + 1;
            }
        }
        items.add(layoutItem(itemFrom, close));
        return items;
    }

    private LayoutItem layoutItem(int from, int toExclusive) {
        int keyIndex = this.edits.nextSignificant(from);
        String key = keyIndex < toExclusive ? this.edits.token(keyIndex).text() : "";
        return new LayoutItem(key, LumenGlslLexer.text(this.edits.tokens(), from, toExclusive).trim());
    }

    private record LayoutItem(String key, String text) {
    }
}
