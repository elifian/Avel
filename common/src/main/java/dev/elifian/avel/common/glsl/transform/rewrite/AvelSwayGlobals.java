package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelTokenEdits;
import java.util.HashSet;
import java.util.Set;

public final class AvelSwayGlobals {
    public static final String FUNCTION = "avel_swayGlobals";
    private static final String SWAY_TIME_SOURCE = "frameTimeCounter";

    private final AvelTokenEdits edits;
    private final Set<String> timeDependentNames = new HashSet<>();
    private final StringBuilder assignments = new StringBuilder();

    private AvelSwayGlobals(AvelTokenEdits edits) {
        this.edits = edits;
        this.timeDependentNames.add(SWAY_TIME_SOURCE);
    }

    public static void rewrite(AvelStageContext stage) {
        if (!stage.isVertex() || !stage.program().writesSwayMotion()) {
            return;
        }
        AvelSwayGlobals globals = new AvelSwayGlobals(stage.edits());
        globals.renameShadowingDeclarations();
        globals.moveTimeDependentInitialisers();
        stage.recordSwayGlobalAssignments(globals.assignments.toString());
    }

    /** The sway prelude turns {@code frameTimeCounter} into a call, so parameters and locals of that name get their own. */
    private void renameShadowingDeclarations() {
        int braceDepth = 0;
        int parenDepth = 0;
        for (int i = 0; i < this.edits.size(); i++) {
            Token token = this.edits.token(i);
            if (token.isPunctuation("{")) {
                braceDepth++;
            } else if (token.isPunctuation("}")) {
                braceDepth--;
            } else if (token.isPunctuation("(")) {
                parenDepth++;
            } else if (token.isPunctuation(")")) {
                parenDepth--;
            } else if (token.isIdentifier(SWAY_TIME_SOURCE) && (braceDepth > 0 || parenDepth > 0) && isDeclarationName(i)) {
                int scopeEnd = braceDepth > 0 ? enclosingBlockEnd(i) : functionEnd(i);
                for (int j = i; j <= scopeEnd; j++) {
                    if (this.edits.token(j).isIdentifier(SWAY_TIME_SOURCE) && !this.edits.token(previousSignificant(j)).isPunctuation(".")) {
                        this.edits.replaceToken(j, AvelGlslTransformer.RENAMED_PREFIX + SWAY_TIME_SOURCE);
                    }
                }
            }
        }
    }

    private boolean isDeclarationName(int index) {
        Token type = this.edits.token(previousSignificant(index));
        if (type.kind() != Kind.IDENTIFIER || type.text().equals("return")) return false;
        Token next = this.edits.token(this.edits.nextSignificant(index + 1));
        return next.isPunctuation(",") || next.isPunctuation(")") || next.isPunctuation(";") || next.isPunctuation("=") || next.isPunctuation("[");
    }

    private int enclosingBlockEnd(int index) {
        int depth = 0;
        for (int i = index; i < this.edits.size(); i++) {
            Token token = this.edits.token(i);
            if (token.isPunctuation("{")) {
                depth++;
            } else if (token.isPunctuation("}") && depth-- == 0) {
                return i;
            }
        }
        return this.edits.size() - 1;
    }

    private int functionEnd(int parameterIndex) {
        for (int i = parameterIndex; i < this.edits.size(); i++) {
            Token token = this.edits.token(i);
            if (token.isPunctuation(";")) return i;
            if (token.isPunctuation("{")) return this.edits.matchingClose(i);
        }
        return this.edits.size() - 1;
    }

    private int previousSignificant(int index) {
        int i = index - 1;
        while (i > 0 && this.edits.token(i).isTrivia()) i--;
        return Math.max(i, 0);
    }

    private void moveTimeDependentInitialisers() {
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(this.edits.tokens())) {
            if (parsed.kind() != StatementKind.DECLARATION || parsed.hasLayout() || !parsed.qualifiers().isEmpty()) {
                continue;
            }
            for (Declarator declarator : parsed.declarators()) {
                if (declarator.hasInitializer()) moveIfTimeDependent(declarator);
            }
        }
    }

    private void moveIfTimeDependent(Declarator declarator) {
        int equals = initialiserStart(declarator);
        if (!readsTimeDependentName(equals + 1, declarator.to())) {
            return;
        }
        this.timeDependentNames.add(declarator.name());
        String initialiser = this.edits.replacedText(equals + 1, declarator.to() + 1).strip();
        this.assignments.append("    ")
                .append(declarator.name())
                .append(" = ")
                .append(initialiser)
                .append(";\n");
        this.edits.blank(equals, declarator.to());
    }

    private int initialiserStart(Declarator declarator) {
        int index = this.edits.nextSignificant(declarator.nameIndex() + 1);
        while (this.edits.token(index).isPunctuation("[")) {
            index = this.edits.nextSignificant(this.edits.matchingClose(index) + 1);
        }
        return index;
    }

    private boolean readsTimeDependentName(int from, int to) {
        for (int i = from; i <= to; i++) {
            Token token = this.edits.token(i);
            if (token.kind() == Kind.IDENTIFIER && this.timeDependentNames.contains(token.text())) return true;
        }
        return false;
    }
}
