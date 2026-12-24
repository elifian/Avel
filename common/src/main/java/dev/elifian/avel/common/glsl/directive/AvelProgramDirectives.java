package dev.elifian.avel.common.glsl.directive;

public record AvelProgramDirectives(int[] drawBuffers, int[] workGroups, float[] workGroupsRender, int[] localSize, int[] mipmappedBuffers) {
    public static final AvelProgramDirectives NONE = new AvelProgramDirectives(null, null, null, null, null);
    public static final String UNWRITTEN_MARKER = "/* unwritten: ";

    public AvelProgramDirectives withDrawBuffers(int[] drawBuffers) {
        return new AvelProgramDirectives(drawBuffers, this.workGroups, this.workGroupsRender, this.localSize, this.mipmappedBuffers);
    }

    public AvelProgramDirectives withLocalSize(int[] localSize) {
        return new AvelProgramDirectives(this.drawBuffers, this.workGroups, this.workGroupsRender, localSize, this.mipmappedBuffers);
    }
}
