package dev.elifian.avel.common.graph;

/**
 * Shader a node runs: a linked program and the specialization of it the node needs.
 *
 * @param program program id the shader compiler resolves
 * @param variant key of the option values the linked program actually reads, empty when it reads none; an option
 *     the program doesn't read leaves the key, and so the node, unchanged
 */
public record AvelGraphShader(String program, String variant) {
    public static AvelGraphShader of(String program) {
        return new AvelGraphShader(program, "");
    }

    public boolean isBlank() {
        return this.program.isBlank();
    }
}
