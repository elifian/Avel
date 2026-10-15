package dev.elifian.chaoslumen.common.pack.load.preprocess;

record LumenDirectiveLine(String line, String name, String arguments, boolean endsInsideBlockComment) {
    private static final char DIRECTIVE_MARKER = '#';

    static boolean isDirective(String line) {
        int firstVisible = LumenTextLines.skipSpaces(line, 0);
        return firstVisible < line.length() && line.charAt(firstVisible) == DIRECTIVE_MARKER;
    }

    static LumenDirectiveLine parse(String line) {
        LumenTextCursor cursor = new LumenTextCursor(line);
        cursor.skipSpaces();
        cursor.consume(DIRECTIVE_MARKER);
        cursor.skipSpaces();
        String name = cursor.readIdentifier();
        LumenScannedLine arguments = LumenCommentScanner.stripComments(line, cursor.position());
        return new LumenDirectiveLine(line, name, arguments.text().trim(), arguments.endsInsideBlockComment());
    }

    String firstArgumentIdentifier() {
        LumenTextCursor cursor = new LumenTextCursor(this.arguments);
        cursor.skipSpaces();
        return cursor.readIdentifier();
    }

    String withoutIndentation() {
        return this.line.substring(LumenTextLines.skipSpaces(this.line, 0));
    }
}
