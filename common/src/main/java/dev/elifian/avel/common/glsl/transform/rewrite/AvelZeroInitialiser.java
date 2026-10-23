package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.glsl.transform.parse.AvelTokenEdits;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelZeroInitialiser {
    private static final Set<String> PRIVATE_VARIABLE_QUALIFIERS = Set.of("precise");
    private static final String INDEX_PREFIX = "avel_zero_";

    private final AvelTokenEdits edits;
    private final List<Token> tokens;
    private final Map<String, List<ParsedStatement>> structs = new HashMap<>();

    private AvelZeroInitialiser(AvelTokenEdits edits) {
        this.edits = edits;
        this.tokens = edits.tokens();
    }

    public static void rewrite(AvelStageContext stage) {
        new AvelZeroInitialiser(stage.edits()).zeroInitialiseAll();
    }

    private void zeroInitialiseAll() {
        collectStructs();
        int scanned = 0;
        int braceDepth = 0;
        for (ParsedStatement parsed : AvelGlslDeclarations.parseCode(this.tokens)) {
            for (; scanned < parsed.statement().from(); scanned++) {
                Token token = this.tokens.get(scanned);
                if (token.isPunctuation("{")) braceDepth++;
                else if (token.isPunctuation("}")) braceDepth--;
            }
            if (isPrivateVariable(parsed)) zeroInitialise(parsed, braceDepth == 0);
        }
    }

    private void collectStructs() {
        int endOfSource = this.tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            if (!this.tokens.get(i).isIdentifier("struct")) continue;
            int name = AvelGlslLexer.nextSignificant(this.tokens, i + 1);
            int open = AvelGlslLexer.nextSignificant(this.tokens, name + 1);
            if (!this.tokens.get(open).isPunctuation("{")) continue;
            int close = AvelGlslLexer.matchingClose(this.tokens, open);
            List<ParsedStatement> members = AvelGlslDeclarations.parseCode(this.tokens.subList(open + 1, close + 1))
                    .stream()
                    .filter(member -> member.kind() == StatementKind.DECLARATION)
                    .toList();
            this.structs.put(this.tokens.get(name).text(), members);
        }
    }

    private boolean isPrivateVariable(ParsedStatement parsed) {
        boolean isPlainDeclaration = parsed.kind() == StatementKind.DECLARATION && !parsed.hasLayout();
        if (!isPlainDeclaration || !PRIVATE_VARIABLE_QUALIFIERS.containsAll(parsed.qualifiers())) return false;
        return AvelGlslTypes.componentCount(parsed.type()) > 0 || this.structs.containsKey(baseType(parsed.type()));
    }

    /** Global arrays and structs stay as they are: their loop of assignments can only run inside a function. */
    private void zeroInitialise(ParsedStatement parsed, boolean isGlobal) {
        StringBuilder assignments = new StringBuilder();
        for (Declarator declarator : parsed.declarators()) {
            if (declarator.hasInitializer() || isWrittenBeforeRead(parsed, declarator)) continue;
            List<String> lengths = lengthsOf(declarator, parsed.type());
            String type = baseType(parsed.type());
            if (lengths.isEmpty() && AvelGlslTypes.componentCount(type) > 0) {
                this.edits.appendAfter(declarator.to(), " = " + type + "(0)");
            } else if (!isGlobal) {
                assignments.append(assignments(declarator.name(), type, lengths, 0));
            }
        }
        if (!assignments.isEmpty()) {
            this.edits.appendAfter(parsed.statement().to(), " " + assignments.toString().strip());
        }
    }

    private String assignments(String target, String type, List<String> lengths, int depth) {
        if (!lengths.isEmpty()) {
            String index = INDEX_PREFIX + depth;
            String body = assignments(target + "[" + index + "]", type, lengths.subList(1, lengths.size()), depth + 1);
            if (body.isEmpty()) return "";
            return "for (int " + index + " = 0; " + index + " < " + lengths.get(0) + "; " + index + "++) { " + body + "} ";
        }
        List<ParsedStatement> members = this.structs.get(type);
        if (members == null) return AvelGlslTypes.componentCount(type) > 0 ? target + " = " + type + "(0); " : "";
        StringBuilder body = new StringBuilder();
        for (ParsedStatement member : members) {
            for (Declarator declarator : member.declarators()) {
                List<String> memberLengths = lengthsOf(declarator, member.type());
                body.append(assignments(target + "." + declarator.name(), baseType(member.type()), memberLengths, depth));
            }
        }
        return body.toString();
    }

    private boolean isWrittenBeforeRead(ParsedStatement parsed, Declarator declarator) {
        if (!lengthsOf(declarator, parsed.type()).isEmpty()) return false;
        int endOfSource = this.tokens.size() - 1;
        int depth = 0;
        for (int i = parsed.statement().to() + 1; i < endOfSource; i++) {
            Token token = this.tokens.get(i);
            if (token.isPunctuation("{") || token.isPunctuation("(") || token.isPunctuation("[")) {
                depth++;
            } else if (token.isPunctuation("}") || token.isPunctuation(")") || token.isPunctuation("]")) {
                depth--;
                if (depth < 0) return true;
            } else if (token.isIdentifier(declarator.name()) && !isMember(i)) {
                return depth == 0 && isPlainAssignment(i);
            }
        }
        return true;
    }

    private boolean isPlainAssignment(int nameIndex) {
        int equals = AvelGlslLexer.nextSignificant(this.tokens, nameIndex + 1);
        int previous = previousSignificant(nameIndex);
        boolean isStatementStart = previous >= 0 && (this.tokens.get(previous).isPunctuation(";") || this.tokens.get(previous).isPunctuation("}"));
        if (!this.tokens.get(equals).isPunctuation("=") || !isStatementStart) return false;
        String name = this.tokens.get(nameIndex).text();
        int endOfSource = this.tokens.size() - 1;
        int depth = 0;
        for (int i = equals + 1; i < endOfSource; i++) {
            Token token = this.tokens.get(i);
            if (token.isPunctuation("(") || token.isPunctuation("[") || token.isPunctuation("{")) {
                depth++;
            } else if (token.isPunctuation(")") || token.isPunctuation("]") || token.isPunctuation("}")) {
                depth--;
            } else if (depth == 0 && token.isPunctuation(";")) {
                return true;
            } else if (token.isIdentifier(name)) {
                return false;
            }
        }
        return false;
    }

    private boolean isMember(int index) {
        int previous = previousSignificant(index);
        return previous >= 0 && this.tokens.get(previous).isPunctuation(".");
    }

    private int previousSignificant(int index) {
        for (int i = index - 1; i >= 0; i--) {
            if (!this.tokens.get(i).isTrivia()) return i;
        }
        return -1;
    }

    private static String baseType(String type) {
        int bracket = type.indexOf('[');
        return bracket < 0 ? type : type.substring(0, bracket);
    }

    private static String arraySuffix(String type) {
        int bracket = type.indexOf('[');
        return bracket < 0 ? "" : type.substring(bracket);
    }

    private static List<String> lengthsOf(Declarator declarator, String type) {
        return lengthsOf(declarator.arraySuffix() + arraySuffix(type));
    }

    private static List<String> lengthsOf(String arraySuffix) {
        List<String> lengths = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < arraySuffix.length(); i++) {
            char character = arraySuffix.charAt(i);
            if (character == '[' && depth++ == 0) start = i + 1;
            else if (character == ']' && --depth == 0) lengths.add(arraySuffix.substring(start, i));
        }
        return lengths;
    }
}
