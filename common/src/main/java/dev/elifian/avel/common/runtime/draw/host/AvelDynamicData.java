//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostGlobals;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.DynamicGpuData;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class AvelDynamicData {
    private static final Map<GpuBufferSlice, Transform> TRANSFORMS = new HashMap<>();
    private static final Map<GpuBufferSlice, TerrainTransform> TERRAIN_TRANSFORMS = new HashMap<>();
    private static final Map<GpuBufferSlice, ChunkSection> CHUNK_SECTIONS = new HashMap<>();
    private static final Map<GpuBufferSlice, Matrix4f> PROJECTIONS = new HashMap<>();

    private AvelDynamicData() {
    }

    public static void recordTransform(GpuBufferSlice slice, DynamicGpuData.Transform source) {
        Transform transform = TRANSFORMS.computeIfAbsent(slice, key -> new Transform());
        transform.modelView.set(source.modelView());
        transform.textureMatrix.set(source.textureMatrix());
        transform.colorModulator.set(source.colorModulator());
        transform.modelOffset.set(source.modelOffset());
    }

    public static void recordTransforms(GpuBufferSlice[] slices, DynamicGpuData.Transform[] sources) {
        for (int i = 0; i < slices.length; i++) recordTransform(slices[i], sources[i]);
    }

    public static void recordTerrainTransform(GpuBufferSlice slice, Matrix4fc modelView, int atlasWidth, int atlasHeight) {
        TerrainTransform transform = TERRAIN_TRANSFORMS.computeIfAbsent(slice, key -> new TerrainTransform());
        transform.modelView.set(modelView);
        transform.atlasWidth = atlasWidth;
        transform.atlasHeight = atlasHeight;
    }

    public static void recordChunkSections(GpuBufferSlice[] slices, DynamicGpuData.ChunkSectionInfo[] sources) {
        for (int i = 0; i < slices.length; i++) {
            ChunkSection section = CHUNK_SECTIONS.computeIfAbsent(slices[i], key -> new ChunkSection());
            DynamicGpuData.ChunkSectionInfo source = sources[i];
            section.x = source.x();
            section.y = source.y();
            section.z = source.z();
            section.visibility = source.visibility();
        }
    }

    public static void recordProjection(GpuBufferSlice slice, Matrix4fc reversedZeroToOne) {
        ChaosGpuHostGlobals.toOpenGlProjection(reversedZeroToOne, PROJECTIONS.computeIfAbsent(slice, key -> new Matrix4f()));
    }

    public static Matrix4fc projection(Object slice) {
        return PROJECTIONS.get(slice);
    }

    public static Transform transform(Object slice) {
        return TRANSFORMS.get(slice);
    }

    public static TerrainTransform terrainTransform(Object slice) {
        return TERRAIN_TRANSFORMS.get(slice);
    }

    public static ChunkSection chunkSection(Object slice) {
        return CHUNK_SECTIONS.get(slice);
    }

    public static final class Transform {
        public final Matrix4f modelView = new Matrix4f();
        public final Matrix4f textureMatrix = new Matrix4f();
        public final Vector4f colorModulator = new Vector4f();
        public final Vector3f modelOffset = new Vector3f();
    }

    public static final class TerrainTransform {
        public final Matrix4f modelView = new Matrix4f();
        public int atlasWidth;
        public int atlasHeight;
    }

    public static final class ChunkSection {
        public int x;
        public int y;
        public int z;
        public float visibility;
    }
}
