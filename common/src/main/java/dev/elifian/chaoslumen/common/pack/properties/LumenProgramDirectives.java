package dev.elifian.chaoslumen.common.pack.properties;

public record LumenProgramDirectives(int[] drawBuffers, int[] workGroups, float[] workGroupsRender, int[] localSize,
        int[] mipmappedBuffers) {
    public static final LumenProgramDirectives NONE = new LumenProgramDirectives(null, null, null, null, null);
}
