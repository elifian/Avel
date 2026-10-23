package dev.elifian.avel.common.pack.properties.directive;

import java.util.Map;

public record AvelProgramDirectives(int[] drawBuffers, int[] workGroups, float[] workGroupsRender, int[] localSize, int[] mipmappedBuffers, Map<String, BoundResource> boundResources, Map<String, Integer> storageBuffers) {
    public static final AvelProgramDirectives NONE = new AvelProgramDirectives(null, null, null, null, null, null, null);
    /** Followed by a target name and the comment's end, drops that target from a manifest pass's writes in this variant. */
    public static final String UNWRITTEN_MARKER = "/* unwritten: ";

    public boolean declaresBindings() {
        return this.boundResources != null;
    }

    public AvelProgramDirectives withDrawBuffers(int[] drawBuffers) {
        return new AvelProgramDirectives(drawBuffers, this.workGroups, this.workGroupsRender, this.localSize, this.mipmappedBuffers, this.boundResources, this.storageBuffers);
    }

    public AvelProgramDirectives withLocalSize(int[] localSize) {
        return new AvelProgramDirectives(this.drawBuffers, this.workGroups, this.workGroupsRender, localSize, this.mipmappedBuffers, this.boundResources, this.storageBuffers);
    }

    public record BoundResource(String uniform, String type, String imageFormat) {
        public boolean isImage() {
            return this.imageFormat != null;
        }
    }
}
