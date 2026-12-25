package dev.elifian.avel.common.runtime.edit;

import dev.elifian.avel.common.runtime.edit.AvelPipelineExport.Attribute;
import dev.elifian.avel.common.runtime.edit.AvelPipelineExport.Declaration;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds top-level pass and option declarations in AvelSL source text, skipping comments, strings and blocks, so the
 * export can rewrite their headers in place and leave the rest of the module byte for byte.
 */
final class AvelSourceScan {
    private final String text;
    private int at;

    private AvelSourceScan(String text) {
        this.text = text;
    }

    /** The header of {@code pass name}, or null when text declares no such pass. */
    static Declaration pass(String text, String name) {
        return new AvelSourceScan(text).find("pass", name);
    }

    /** The declaration of {@code option ... name = literal}, or null when text declares no such option. */
    static Declaration option(String text, String name) {
        return new AvelSourceScan(text).find("option", name);
    }

    private Declaration find(String keyword, String name) {
        int depth = 0;
        boolean isStatementStart = true;
        while (this.skipSpace() < this.text.length()) {
            char c = this.text.charAt(this.at);
            if (Character.isJavaIdentifierStart(c)) {
                String word = this.identifier();
                if (depth == 0 && isStatementStart && word.equals(keyword)) {
                    Declaration declaration = keyword.equals("pass") ? this.passHeader(name) : this.optionHeader(name);
                    if (declaration != null) return declaration;
                }
                isStatementStart = false;
                continue;
            }
            if (c == '"') {
                this.skipString();
                isStatementStart = false;
                continue;
            }
            if (c == '{') depth++;
            else if (c == '}') depth--;
            isStatementStart = c == ';' || c == '{' || c == '}';
            this.at++;
        }
        return null;
    }

    private Declaration passHeader(String name) {
        this.skipSpace();
        if (!this.identifier().equals(name)) return null;
        int nameEnd = this.at;
        return new Declaration(nameEnd, null, -1, -1, this.attributes('{'));
    }

    private Declaration optionHeader(String name) {
        this.skipSpace();
        String type = this.identifier();
        if (type.equals("live")) {
            this.skipSpace();
            type = this.identifier();
        }
        this.skipSpace();
        if (!this.identifier().equals(name)) return null;
        int nameEnd = this.at;
        this.skipSpace();
        this.at++;
        int valueStart = this.skipSpace();
        while (this.at < this.text.length() && !Character.isWhitespace(this.text.charAt(this.at)) && this.text.charAt(this.at) != ';') this.at++;
        int valueEnd = this.at;
        return new Declaration(nameEnd, type, valueStart, valueEnd, this.attributes(';'));
    }

    /** Attributes up to the closing character: {@code name} or {@code name(arguments)}. */
    private List<Attribute> attributes(char closing) {
        List<Attribute> attributes = new ArrayList<>();
        while (true) {
            int spaceStart = this.at;
            int start = this.skipSpace();
            if (start >= this.text.length() || this.text.charAt(start) == closing) return attributes;
            String name = this.identifier();
            int afterName = this.at;
            List<String> arguments = new ArrayList<>();
            if (this.skipSpace() < this.text.length() && this.text.charAt(this.at) == '(') {
                arguments = this.arguments();
            } else {
                this.at = afterName;
            }
            attributes.add(new Attribute(name, arguments, spaceStart, start, this.at));
        }
    }

    /** Top-level comma separated arguments of the parenthesis at the cursor, trimmed; leaves the cursor after it. */
    private List<String> arguments() {
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int argumentStart = this.at + 1;
        while (this.at < this.text.length()) {
            char c = this.text.charAt(this.at);
            if (c == '"') {
                this.skipString();
                continue;
            }
            if (c == '(') {
                depth++;
            } else if (c == ')' && --depth == 0) {
                String last = this.text.substring(argumentStart, this.at).trim();
                if (!last.isEmpty()) arguments.add(last);
                this.at++;
                return arguments;
            } else if (c == ',' && depth == 1) {
                arguments.add(this.text.substring(argumentStart, this.at).trim());
                argumentStart = this.at + 1;
            }
            this.at++;
        }
        return arguments;
    }

    private String identifier() {
        int start = this.at;
        while (this.at < this.text.length() && Character.isJavaIdentifierPart(this.text.charAt(this.at))) this.at++;
        if (this.at == start) this.at++;
        return this.text.substring(start, this.at);
    }

    private void skipString() {
        this.at++;
        while (this.at < this.text.length() && this.text.charAt(this.at) != '"') {
            if (this.text.charAt(this.at) == '\\') this.at++;
            this.at++;
        }
        this.at++;
    }

    /** Skips whitespace and comments; returns the new cursor. */
    private int skipSpace() {
        while (this.at < this.text.length()) {
            char c = this.text.charAt(this.at);
            if (Character.isWhitespace(c)) {
                this.at++;
            } else if (this.text.startsWith("//", this.at)) {
                int end = this.text.indexOf('\n', this.at);
                this.at = end < 0 ? this.text.length() : end + 1;
            } else if (this.text.startsWith("/*", this.at)) {
                int end = this.text.indexOf("*/", this.at + 2);
                this.at = end < 0 ? this.text.length() : end + 2;
            } else {
                break;
            }
        }
        return this.at;
    }
}
