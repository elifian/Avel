package dev.elifian.chaoslumen.common.pack.properties.directive;

import java.util.Map;

public record LumenProgramDirectives(int[] drawBuffers, int[] workGroups, float[] workGroupsRender, int[] localSize,
        int[] mipmappedBuffers, Map<String, BoundResource> boundResources, Map<String, Integer> storageBuffers,
        boolean runsAsync) {
    public static final LumenProgramDirectives NONE = new LumenProgramDirectives(null, null, null, null, null, null,
            null, false);

    public boolean declaresBindings() {
        return this.boundResources != null;
    }

    public LumenProgramDirectives asAsync() {
        return new LumenProgramDirectives(this.drawBuffers, this.workGroups, this.workGroupsRender, this.localSize,
                this.mipmappedBuffers, this.boundResources, this.storageBuffers, true);
    }

    public LumenProgramDirectives withLocalSize(int[] localSize) {
        return new LumenProgramDirectives(this.drawBuffers, this.workGroups, this.workGroupsRender, localSize,
                this.mipmappedBuffers, this.boundResources, this.storageBuffers, this.runsAsync);
    }

    public record BoundResource(String uniform, String type, String imageFormat) {
        public boolean isImage() {
            return this.imageFormat != null;
        }
    }
}
