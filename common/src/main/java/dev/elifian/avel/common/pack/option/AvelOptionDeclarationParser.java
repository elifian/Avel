package dev.elifian.avel.common.pack.option;

import dev.elifian.avel.common.pack.load.preprocess.AvelTextCursor;
import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import dev.elifian.avel.common.pack.option.AvelOptionSet.Kind;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.properties.AvelPropertiesParser;
import java.util.List;
import java.util.Set;

final class AvelOptionDeclarationParser {
    static final String COMMENT_MARKER = "//";
    static final String TRUE_LITERAL = "true";
    private static final String FALSE_LITERAL = "false";
    private static final String DEFINE_DIRECTIVE = "#define";
    private static final String CONST_KEYWORD = "const";
    private static final char MACRO_PARAMETERS_OPEN = '(';
    private static final char ASSIGNMENT = '=';
    private static final char STATEMENT_END = ';';
    private static final String BOOL_TYPE = "bool";
    private static final Set<String> CONSTANT_TYPES = Set.of("int", "float", BOOL_TYPE);
    private static final List<String> BOOLEAN_VALUES = List.of(TRUE_LITERAL, FALSE_LITERAL);
    private static final String UNTYPED = null;
    private static final List<String> NO_ALLOWED_VALUES = List.of();
    private static final char ALLOWED_VALUES_OPEN = '[';
    private static final char ALLOWED_VALUES_CLOSE = ']';
    private static final int NOT_FOUND = -1;

    private AvelOptionDeclarationParser() {
    }

    static boolean mayDeclareOption(String line) {
        return line.contains(DEFINE_DIRECTIVE) || line.contains(CONST_KEYWORD);
    }

    static AvelOptionDeclaration parse(String text, String sourcePath) {
        AvelTextCursor line = new AvelTextCursor(text);
        line.skipSpaces();
        int declarationStart = line.position();
        boolean isCommentedOut = line.consume(COMMENT_MARKER);
        if (isCommentedOut) {
            line.skipSpaces();
        }
        if (line.consume(DEFINE_DIRECTIVE)) {
            return parseDefineOption(line, isCommentedOut, declarationStart, sourcePath);
        }
        if (!isCommentedOut && line.consume(CONST_KEYWORD)) {
            return parseConstOption(line, declarationStart, sourcePath);
        }
        return null;
    }

    private static AvelOptionDeclaration parseDefineOption(AvelTextCursor line, boolean isCommentedOut,
            int declarationStart, String sourcePath) {
        if (!line.isAtSpace()) {
            return null;
        }
        line.skipSpaces();
        if (!line.isAtIdentifierStart()) {
            return null;
        }
        String name = line.readIdentifier();
        boolean isFunctionLikeMacro = line.isAt(MACRO_PARAMETERS_OPEN);
        if (isFunctionLikeMacro) {
            return null;
        }
        line.skipSpaces();
        if (isAtEndOrComment(line)) {
            return parseToggleOption(name, isCommentedOut, declarationStart, sourcePath);
        }
        if (isCommentedOut) {
            return null;
        }
        return parseValueDefineOption(line, name, declarationStart, sourcePath);
    }

    private static boolean isAtEndOrComment(AvelTextCursor line) {
        return line.isAtEnd() || line.isAt(COMMENT_MARKER);
    }

    private static AvelOptionDeclaration parseToggleOption(String name, boolean isCommentedOut, int declarationStart,
            String sourcePath) {
        String defaultValue = Boolean.toString(!isCommentedOut);
        AvelOption option = new AvelOption(name, Kind.TOGGLE, UNTYPED, defaultValue, NO_ALLOWED_VALUES, sourcePath);
        return AvelOptionDeclaration.toggle(option, isCommentedOut, declarationStart);
    }

    private static AvelOptionDeclaration parseValueDefineOption(AvelTextCursor line, String name,
            int declarationStart, String sourcePath) {
        int valueStart = line.position();
        skipDefineValue(line);
        int valueEnd = line.position();
        String value = line.textSince(valueStart);
        line.skipSpaces();
        if (!isAtEndOrComment(line)) {
            return null;
        }
        List<String> allowedValues = parseAllowedValues(readCommentText(line), value);
        if (allowedValues == null) {
            return null;
        }
        AvelOption option = new AvelOption(name, Kind.DEFINE, UNTYPED, value, allowedValues, sourcePath);
        return AvelOptionDeclaration.valued(option, declarationStart, valueStart, valueEnd);
    }

    private static void skipDefineValue(AvelTextCursor line) {
        while (!line.isAtEnd() && !line.isAtSpace() && !line.isAt(COMMENT_MARKER)) {
            line.advance();
        }
    }

    private static String readCommentText(AvelTextCursor line) {
        line.consume(COMMENT_MARKER);
        return line.remaining();
    }

    private static AvelOptionDeclaration parseConstOption(AvelTextCursor line, int declarationStart,
            String sourcePath) {
        if (!line.isAtSpace()) {
            return null;
        }
        line.skipSpaces();
        String type = line.readIdentifier();
        if (!CONSTANT_TYPES.contains(type)) {
            return null;
        }
        line.skipSpaces();
        if (!line.isAtIdentifierStart()) {
            return null;
        }
        String name = line.readIdentifier();
        line.skipSpaces();
        if (!line.consume(ASSIGNMENT)) {
            return null;
        }
        line.skipSpaces();
        return parseConstValue(line, type, name, declarationStart, sourcePath);
    }

    private static AvelOptionDeclaration parseConstValue(AvelTextCursor line, String type, String name,
            int declarationStart, String sourcePath) {
        int valueStart = line.position();
        int statementEnd = line.text().indexOf(STATEMENT_END, valueStart);
        if (statementEnd == NOT_FOUND) {
            return null;
        }
        int valueEnd = trimTrailingSpaces(line.text(), valueStart, statementEnd);
        if (valueEnd == valueStart) {
            return null;
        }
        String value = line.text().substring(valueStart, valueEnd);
        line.moveTo(statementEnd + 1);
        line.skipSpaces();
        if (!isAtEndOrComment(line)) {
            return null;
        }
        List<String> allowedValues = allowedConstantValues(type, value, readCommentText(line));
        if (allowedValues == null) {
            return null;
        }
        AvelOption option = new AvelOption(name, Kind.CONSTANT, type, value, allowedValues, sourcePath);
        return AvelOptionDeclaration.valued(option, declarationStart, valueStart, valueEnd);
    }

    private static int trimTrailingSpaces(String text, int start, int end) {
        while (end > start && AvelTextLines.isSpace(text.charAt(end - 1))) {
            end--;
        }
        return end;
    }

    private static List<String> allowedConstantValues(String type, String value, String comment) {
        if (!type.equals(BOOL_TYPE)) {
            return parseAllowedValues(comment, value);
        }
        boolean isBooleanLiteral = BOOLEAN_VALUES.contains(value);
        return isBooleanLiteral ? BOOLEAN_VALUES : null;
    }

    private static List<String> parseAllowedValues(String comment, String defaultValue) {
        int open = comment.indexOf(ALLOWED_VALUES_OPEN);
        int close = comment.indexOf(ALLOWED_VALUES_CLOSE, open + 1);
        if (open == NOT_FOUND || close == NOT_FOUND) {
            return null;
        }
        List<String> allowedValues = AvelPropertiesParser.splitWords(comment.substring(open + 1, close));
        if (!allowedValues.contains(defaultValue)) {
            allowedValues.add(defaultValue);
        }
        return List.copyOf(allowedValues);
    }
}
