package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextCursor;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextLines;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.Map;
import java.util.Set;

final class LumenConstDeclarations {
    private static final String CONST_KEYWORD = "const";
    private static final char ASSIGNMENT = '=';
    private static final char STATEMENT_END = ';';
    private static final char CONSTRUCTOR_OPEN = '(';
    private static final String CONSTRUCTOR_CLOSE = ")";
    private static final String ARGUMENT_SEPARATOR = ",";
    private static final char DECIMAL_POINT = '.';
    private static final int SIGN_LENGTH = 1;
    private static final Set<String> CONST_TYPES = Set.of("int", "uint", "float", "bool", "vec2", "vec3", "vec4",
            "ivec2", "ivec3", "ivec4", "uvec2", "uvec3", "uvec4", "bvec2", "bvec3", "bvec4");

    private LumenConstDeclarations() {
    }

    static void collect(String text, Map<String, String> constants) {
        TopLevelScope scope = new TopLevelScope();
        for (String line : LumenTextLines.split(text)) {
            if (scope.isAtTopLevel()) {
                parseConstDeclaration(line, constants);
            }
            scope.trackLine(line);
        }
    }

    private static void parseConstDeclaration(String line, Map<String, String> constants) {
        LumenTextCursor cursor = new LumenTextCursor(line);
        cursor.skipSpaces();
        if (!cursor.consume(CONST_KEYWORD) || !cursor.isAtSpace()) {
            return;
        }
        cursor.skipSpaces();
        if (!CONST_TYPES.contains(cursor.readIdentifier())) {
            return;
        }
        cursor.skipSpaces();
        if (!cursor.isAtIdentifierStart()) {
            return;
        }
        String name = cursor.readIdentifier();
        cursor.skipSpaces();
        String initializer = readInitializer(cursor);
        if (initializer != null && isLiteral(initializer)) {
            constants.put(name, initializer);
        }
    }

    private static String readInitializer(LumenTextCursor cursor) {
        if (!cursor.consume(ASSIGNMENT)) {
            return null;
        }
        int statementEnd = cursor.text().indexOf(STATEMENT_END, cursor.position());
        if (statementEnd < 0) {
            return null;
        }
        return cursor.text().substring(cursor.position(), statementEnd).trim();
    }

    private static boolean isLiteral(String value) {
        if (value.isEmpty()) {
            return false;
        }
        return isSingleToken(value) || isVectorConstructor(value);
    }

    private static boolean isVectorConstructor(String value) {
        int open = value.indexOf(CONSTRUCTOR_OPEN);
        if (open <= 0 || !value.endsWith(CONSTRUCTOR_CLOSE) || !CONST_TYPES.contains(value.substring(0, open).trim())) {
            return false;
        }
        String arguments = value.substring(open + 1, value.length() - CONSTRUCTOR_CLOSE.length());
        for (String argument : arguments.split(ARGUMENT_SEPARATOR)) {
            if (!isNumberOrBoolean(argument.trim())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isNumberOrBoolean(String argument) {
        if (argument.isEmpty() || !isSingleToken(argument)) {
            return false;
        }
        boolean isIdentifier = LumenTextLines.isIdentifierStart(argument.charAt(0));
        return !isIdentifier || LumenLiterals.isBoolean(argument);
    }

    private static boolean isSingleToken(String value) {
        int tokenStart = hasSignPrefix(value) ? SIGN_LENGTH : 0;
        if (tokenStart >= value.length()) {
            return false;
        }
        for (int i = tokenStart; i < value.length(); i++) {
            if (!isTokenCharacter(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasSignPrefix(String value) {
        char first = value.charAt(0);
        return first == '-' || first == '+';
    }

    private static boolean isTokenCharacter(char character) {
        return LumenTextLines.isIdentifierPart(character) || character == DECIMAL_POINT;
    }

    private static final class TopLevelScope {
        private static final String LINE_COMMENT_START = "//";
        private static final String BLOCK_COMMENT_START = "/*";
        private static final String BLOCK_COMMENT_END = "*/";
        private static final char BLOCK_OPEN = '{';
        private static final char BLOCK_CLOSE = '}';

        private int braceDepth;
        private boolean isInsideBlockComment;

        boolean isAtTopLevel() {
            return this.braceDepth == 0;
        }

        void trackLine(String line) {
            LumenTextCursor cursor = new LumenTextCursor(line);
            while (!cursor.isAtEnd()) {
                if (this.isInsideBlockComment) {
                    skipBlockCommentCharacter(cursor);
                } else if (cursor.isAt(LINE_COMMENT_START)) {
                    return;
                } else if (cursor.consume(BLOCK_COMMENT_START)) {
                    this.isInsideBlockComment = true;
                } else {
                    trackBrace(cursor.current());
                    cursor.advance();
                }
            }
        }

        private void skipBlockCommentCharacter(LumenTextCursor cursor) {
            if (cursor.consume(BLOCK_COMMENT_END)) {
                this.isInsideBlockComment = false;
            } else {
                cursor.advance();
            }
        }

        private void trackBrace(char character) {
            if (character == BLOCK_OPEN) {
                this.braceDepth++;
            } else if (character == BLOCK_CLOSE && this.braceDepth > 0) {
                this.braceDepth--;
            }
        }
    }
}
