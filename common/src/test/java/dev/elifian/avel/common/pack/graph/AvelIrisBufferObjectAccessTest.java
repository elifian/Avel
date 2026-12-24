package dev.elifian.avel.common.pack.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AvelIrisBufferObjectAccessTest {
    private static final String VERTEX = """
            #version 430
            layout(std430, binding = 0) readonly buffer Exposure { float exposure; };
            layout(std430, binding = 3) writeonly buffer Histogram { uint bins[]; };
            void main() {}
            """;
    private static final String FRAGMENT = """
            #version 430
            layout(std430, binding = 1) buffer Voxels { uint voxels[]; };
            layout(std430, binding = 3) readonly buffer Histogram { uint bins[]; };
            layout(std430, binding = 5) buffer Missing { uint values[]; };
            out vec4 color;
            void main() { color = vec4(1.0); }
            """;

    @Test
    void declaredBlocksAtExistingIndicesWithTheirDirection() {
        List<AvelGraphAccess> accesses = AvelIrisGraphImporter.bufferObjectAccesses(List.of(VERTEX, FRAGMENT), Set.of(0, 1, 2, 3));

        assertEquals(List.of(AvelGraphAccess.of("bufferObject0", AvelGraphUsage.STORAGE_READ), AvelGraphAccess.of("bufferObject1", AvelGraphUsage.STORAGE_READ_WRITE), AvelGraphAccess.of("bufferObject3", AvelGraphUsage.STORAGE_READ_WRITE)), accesses);
    }

    @Test
    void writeOnlyBlockOnlyWrites() {
        assertEquals(List.of(AvelGraphAccess.of("bufferObject3", AvelGraphUsage.STORAGE_WRITE)), AvelIrisGraphImporter.bufferObjectAccesses(List.of(VERTEX), Set.of(3)));
    }
}
