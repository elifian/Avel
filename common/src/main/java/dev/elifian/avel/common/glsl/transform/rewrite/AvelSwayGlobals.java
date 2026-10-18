package dev.elifian.avel.common.glsl.transform.rewrite;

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
        globals.moveTimeDependentInitialisers();
        stage.recordSwayGlobalAssignments(globals.assignments.toString());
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
