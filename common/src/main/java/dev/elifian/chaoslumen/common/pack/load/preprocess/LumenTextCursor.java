package dev.elifian.chaoslumen.common.pack.load.preprocess;

public final class LumenTextCursor {
    private final String text;
    private int position;

    public LumenTextCursor(String text) {
        this(text, 0);
    }

    public LumenTextCursor(String text, int position) {
        this.text = text;
        this.position = position;
    }

    public String text() {
        return this.text;
    }

    public int position() {
        return this.position;
    }

    public void moveTo(int position) {
        this.position = position;
    }

    public boolean isAtEnd() {
        return this.position >= this.text.length();
    }

    public char current() {
        return this.text.charAt(this.position);
    }

    public boolean isAt(char expected) {
        return !isAtEnd() && current() == expected;
    }

    public boolean isAt(String expected) {
        return this.text.startsWith(expected, this.position);
    }

    public boolean isAtSpace() {
        return !isAtEnd() && LumenTextLines.isSpace(current());
    }

    public boolean isAtIdentifierStart() {
        return !isAtEnd() && LumenTextLines.isIdentifierStart(current());
    }

    public void advance() {
        this.position++;
    }

    public void advance(int count) {
        this.position += count;
    }

    public boolean consume(char expected) {
        if (!isAt(expected)) {
            return false;
        }
        this.position++;
        return true;
    }

    public boolean consume(String expected) {
        if (!isAt(expected)) {
            return false;
        }
        this.position += expected.length();
        return true;
    }

    public void skipSpaces() {
        this.position = LumenTextLines.skipSpaces(this.text, this.position);
    }

    public String readIdentifier() {
        int start = this.position;
        this.position = LumenTextLines.skipIdentifier(this.text, start);
        return this.text.substring(start, this.position);
    }

    public String textSince(int start) {
        return this.text.substring(start, this.position);
    }

    public String remaining() {
        return this.text.substring(Math.min(this.position, this.text.length()));
    }
}
