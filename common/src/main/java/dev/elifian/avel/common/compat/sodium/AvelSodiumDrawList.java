//#file-if MC >= 26.3
package dev.elifian.avel.common.compat.sodium;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPrimitive;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkDrawIndexedIndirectCommand;
import org.lwjgl.vulkan.VkMultiDrawIndexedInfoEXT;

final class AvelSodiumDrawList {
    private static final int REGIONS_PER_DRAW = 256;
    private static final int REGION_OFFSET_FLOATS = 4;
    private static final int COMMAND_BYTES = VkDrawIndexedIndirectCommand.SIZEOF;
    private static final int INITIAL_COMMANDS = 1024;

    private final List<Bucket> buckets = new ArrayList<>();
    private int bucketCount;
    private boolean isOrdered;
    private int maxElementCount;
    private int regionSerial;
    private GpuBuffer regionGeometry;
    private ChaosGpuVertexInput regionInput;
    private GpuBuffer regionIndices;
    private float regionX;
    private float regionY;
    private float regionZ;
    private AvelChunkTransform transform;
    private Bucket currentBucket;

    int maxElementCount() {
        return this.maxElementCount;
    }

    void clear(boolean isOrdered) {
        for (int i = 0; i < this.bucketCount; i++) this.buckets.get(i).clear();
        this.bucketCount = 0;
        this.isOrdered = isOrdered;
        this.maxElementCount = 0;
        this.regionGeometry = null;
        this.regionInput = null;
        this.regionIndices = null;
        this.transform = null;
        this.currentBucket = null;
    }

    void beginRegion(GpuBuffer geometry, ChaosGpuVertexInput input, GpuBuffer indices, int elementCount, float offsetX, float offsetY, float offsetZ) {
        this.regionSerial++;
        this.regionGeometry = geometry;
        this.regionInput = input;
        this.regionIndices = indices;
        this.regionX = offsetX;
        this.regionY = offsetY;
        this.regionZ = offsetZ;
        this.maxElementCount = Math.max(this.maxElementCount, elementCount);
        this.currentBucket = null;
    }

    void selectTransform(AvelChunkTransform transform) {
        if (transform != this.transform) {
            this.transform = transform;
            this.currentBucket = null;
        }
    }

    void addMultiDrawCommands(long source, int first, int count) {
        Bucket bucket = regionBucket(count);
        long command = source + (long) first * VkMultiDrawIndexedInfoEXT.SIZEOF;
        for (int i = 0; i < count; i++, command += VkMultiDrawIndexedInfoEXT.SIZEOF) {
            bucket.putCommand(VkMultiDrawIndexedInfoEXT.nindexCount(command), VkMultiDrawIndexedInfoEXT.nfirstIndex(command), VkMultiDrawIndexedInfoEXT.nvertexOffset(command));
        }
    }

    void addIndirectCommands(long source, int first, int count) {
        Bucket bucket = regionBucket(count);
        long command = source + (long) first * COMMAND_BYTES;
        for (int i = 0; i < count; i++, command += COMMAND_BYTES) {
            bucket.putCommand(VkDrawIndexedIndirectCommand.nindexCount(command), VkDrawIndexedIndirectCommand.nfirstIndex(command), VkDrawIndexedIndirectCommand.nvertexOffset(command));
        }
    }

    void draw(ChaosGpuExecutor executor, ChaosGpuRenderPass pass, ChaosGpuBuffer sharedIndices, int regionOffsetUniform, TransformSelector transforms) {
        for (int i = 0; i < this.bucketCount; i++) {
            Bucket bucket = this.buckets.get(i);
            transforms.select(bucket.transform);
            pass.uniformFloat4Array(regionOffsetUniform, bucket.regionOffsets.flip());
            pass.setVertexInput(bucket.input);
            ChaosGpuBuffer indices = bucket.indices == null ? sharedIndices : executor.foreignBuffer(bucket.indices);
            pass.multiDrawIndexedIndirect(ChaosGpuPrimitive.TRIANGLES, indices, true, bucket.commandsAddress, bucket.commandCount);
        }
    }

    private Bucket regionBucket(int commandCount) {
        Bucket bucket = this.currentBucket;
        if (bucket == null) {
            bucket = findBucket();
            this.currentBucket = bucket;
        }
        bucket.addRegion(this.regionSerial, this.regionX, this.regionY, this.regionZ);
        bucket.reserveCommands(commandCount);
        return bucket;
    }

    private Bucket findBucket() {
        int first = this.isOrdered ? Math.max(0, this.bucketCount - 1) : 0;
        for (int i = first; i < this.bucketCount; i++) {
            Bucket bucket = this.buckets.get(i);
            if (bucket.accepts(this.regionGeometry, this.regionIndices, this.transform, this.regionSerial)) {
                return bucket;
            }
        }
        if (this.bucketCount == this.buckets.size()) this.buckets.add(new Bucket());
        Bucket bucket = this.buckets.get(this.bucketCount++);
        bucket.open(this.regionGeometry, this.regionInput, this.regionIndices, this.transform);
        return bucket;
    }

    @FunctionalInterface
    interface TransformSelector {
        void select(AvelChunkTransform transform);
    }

    private static final class Bucket {
        private final FloatBuffer regionOffsets = MemoryUtil.memAllocFloat(REGIONS_PER_DRAW * REGION_OFFSET_FLOATS);
        private ByteBuffer commands = MemoryUtil.memAlloc(INITIAL_COMMANDS * COMMAND_BYTES);
        private long commandsAddress = MemoryUtil.memAddress0(this.commands);
        private GpuBuffer geometry;
        private ChaosGpuVertexInput input;
        private GpuBuffer indices;
        private AvelChunkTransform transform;
        private int commandCount;
        private int regionCount;
        private int lastRegionSerial;

        void open(GpuBuffer geometry, ChaosGpuVertexInput input, GpuBuffer indices, AvelChunkTransform transform) {
            this.geometry = geometry;
            this.input = input;
            this.indices = indices;
            this.transform = transform;
        }

        void clear() {
            this.regionOffsets.clear();
            this.geometry = null;
            this.input = null;
            this.indices = null;
            this.transform = null;
            this.commandCount = 0;
            this.regionCount = 0;
            this.lastRegionSerial = 0;
        }

        boolean accepts(GpuBuffer geometry, GpuBuffer indices, AvelChunkTransform transform, int regionSerial) {
            return geometry == this.geometry && indices == this.indices && transform == this.transform && (regionSerial == this.lastRegionSerial || this.regionCount < REGIONS_PER_DRAW);
        }

        void addRegion(int regionSerial, float x, float y, float z) {
            if (regionSerial != this.lastRegionSerial) {
                this.regionOffsets.put(x)
                        .put(y)
                        .put(z)
                        .put(0.0F);
                this.regionCount++;
                this.lastRegionSerial = regionSerial;
            }
        }

        void reserveCommands(int count) {
            long required = (long) (this.commandCount + count) * COMMAND_BYTES;
            int capacity = this.commands.capacity();
            if (required > capacity) {
                while (capacity < required) capacity *= 2;
                this.commands = MemoryUtil.memRealloc(this.commands, capacity);
                this.commandsAddress = MemoryUtil.memAddress0(this.commands);
            }
        }

        void putCommand(int indexCount, int firstIndex, int vertexOffset) {
            long command = this.commandsAddress + (long) this.commandCount * COMMAND_BYTES;
            MemoryUtil.memPutInt(command + VkDrawIndexedIndirectCommand.INDEXCOUNT, indexCount);
            MemoryUtil.memPutInt(command + VkDrawIndexedIndirectCommand.INSTANCECOUNT, 1);
            MemoryUtil.memPutInt(command + VkDrawIndexedIndirectCommand.FIRSTINDEX, firstIndex);
            MemoryUtil.memPutInt(command + VkDrawIndexedIndirectCommand.VERTEXOFFSET, vertexOffset);
            MemoryUtil.memPutInt(command + VkDrawIndexedIndirectCommand.FIRSTINSTANCE, this.regionCount - 1);
            this.commandCount++;
        }
    }
}
