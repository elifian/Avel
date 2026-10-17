package dev.elifian.avel.common.pack.properties.directive;

import java.util.Map;

public record AvelProgramDirectives(int[] drawBuffers, int[] workGroups, float[] workGroupsRender, int[] localSize,
        int[] mipmappedBuffers, Map<String, BoundResource> boundResources, Map<String, Integer> storageBuffers,
        boolean runsAsync) {
    public static final AvelProgramDirectives NONE = new AvelProgramDirectives(null, null, null, null, null, null,
            null, false);

    public boolean declaresBindings() {
        return this.boundResources != null;
    }

    public AvelProgramDirectives asAsync() {
        return new AvelProgramDirectives(this.drawBuffers, this.workGroups, this.workGroupsRender, this.localSize,
                this.mipmappedBuffers, this.boundResources, this.storageBuffers, true);
    }

    public AvelProgramDirectives withLocalSize(int[] localSize) {
        return new AvelProgramDirectives(this.drawBuffers, this.workGroups, this.workGroupsRender, localSize,
                this.mipmappedBuffers, this.boundResources, this.storageBuffers, this.runsAsync);
    }

    public record BoundResource(String uniform, String type, String imageFormat) {
        public boolean isImage() {
            return this.imageFormat != null;
        }
    }
}
