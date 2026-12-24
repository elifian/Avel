package dev.elifian.avel.common.shader.syntax;

/** A line in an AvelSL source file; {@code file} is the module path the source was loaded under, {@code line} counts from 1. */
public record AvelShaderLocation(String file, int line) {
    @Override
    public String toString() {
        return this.file + ":" + this.line;
    }
}
