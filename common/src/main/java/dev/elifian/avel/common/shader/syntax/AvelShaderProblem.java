package dev.elifian.avel.common.shader.syntax;

/** A definite error in AvelSL source, reported at the line that causes it. */
public record AvelShaderProblem(AvelShaderLocation location, String message) {
    @Override
    public String toString() {
        return this.location + ": " + this.message;
    }
}
