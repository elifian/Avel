package dev.elifian.avel.common.pack.load.preprocess;

import dev.elifian.avel.common.glsl.text.AvelTextCursor;
import dev.elifian.avel.common.glsl.text.AvelTextLines;

record AvelDirectiveLine(String line, String name, String arguments, boolean endsInsideBlockComment) {
    private static final char DIRECTIVE_MARKER = '#';

    static boolean isDirective(String line) {
        int firstVisible = AvelTextLines.skipSpaces(line, 0);
        return firstVisible < line.length() && line.charAt(firstVisible) == DIRECTIVE_MARKER;
    }

    static AvelDirectiveLine parse(String line) {
        AvelTextCursor cursor = new AvelTextCursor(line);
        cursor.skipSpaces();
        cursor.consume(DIRECTIVE_MARKER);
        cursor.skipSpaces();
        String name = cursor.readResourceLocation();
        AvelScannedLine arguments = AvelCommentScanner.stripComments(line, cursor.position());
        return new AvelDirectiveLine(line, name, arguments.text().trim(), arguments.endsInsideBlockComment());
    }

    String firstArgumentIdentifier() {
        AvelTextCursor cursor = new AvelTextCursor(this.arguments);
        cursor.skipSpaces();
        return cursor.readResourceLocation();
    }

    String withoutIndentation() {
        return this.line.substring(AvelTextLines.skipSpaces(this.line, 0));
    }
}
