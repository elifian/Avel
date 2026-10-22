//#file-if MC >= 26.3
package dev.elifian.avel.common.compat.sodium;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.avel.common.compat.sodium.vertex.AvelSodiumChunkVertex;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.mixin.compat.sodium.render.VKIndirectDrawBatchAccessor;
import dev.elifian.avel.common.mixin.compat.sodium.render.VKMultiDrawBatchAccessor;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
import dev.elifian.avel.common.runtime.draw.host.AvelHostVertexInputs;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostGlobals;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import net.caffeinemc.mods.sodium.client.gpu.GPULimits;
import net.caffeinemc.mods.sodium.client.gpu.device.backend.DrawBackend;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.VKIndirectDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class AvelSodiumTerrain {
    private static final AvelVertexLayout TERRAIN_VERTEX_LAYOUT = AvelVertexLayouts.sodium08();
    private static final String VERTEX_LAYOUT = TERRAIN_VERTEX_LAYOUT.name();
    private static final String VERTEX_INPUT_LABEL = "avel sodium region";
    private static final int DRAW_HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT;
    private static final double SUB_TEXEL_OFFSET = 3.0517578E-5F;
    private static final String[] CAMERA_PASS_LABELS = createPassLabels("avel sodium ");
    private static final String[] SHADOW_PASS_LABELS = createPassLabels("avel sodium shadow ");
    private static final Set<AvelTerrainProgram> PROGRAMS_THAT_FAILED_TO_BIND = Collections.newSetFromMap(new WeakHashMap<>());
    private static final ChaosGpuHostState HOST_STATE_BEFORE_DRAW = new ChaosGpuHostState();
    private static final AvelSodiumSectionDraws.RunDrawer COMMAND_RANGE_COLLECTOR = AvelSodiumTerrain::collectCommandRange;
    private static final AvelSodiumDrawList.TransformSelector TRANSFORM_SELECTOR = AvelSodiumTerrain::applySectionTransform;
    private static final Matrix4f CAMERA_PROJECTION = new Matrix4f();

    private static final AvelSodiumDrawList DRAW_LIST = new AvelSodiumDrawList();
    private static AvelTerrainProgram activeProgram;
    private static Matrix4fc modelView;
    private static Matrix4fc projection;
    private static MultiDrawBatch collectingBatch;

    private AvelSodiumTerrain() {
    }

    public static AvelVertexLayout terrainVertexLayout() {
        return TERRAIN_VERTEX_LAYOUT;
    }

    public static boolean drawCamera(AvelSodiumChunkRenderer renderer, ChunkRenderMatrices matrices, ChunkRenderListIterable renderLists, TerrainRenderPass pass, CameraTransform camera, boolean indexedRenderingEnabled) {
        TerrainLayer layer = terrainLayerOf(pass);
        AvelTerrainProgram program = findUsableProgram(layer);
        if (program == null) return false;
        Matrix4fc openGlProjection = ChaosGpuHostGlobals.toOpenGlProjection(matrices.projection(), CAMERA_PROJECTION);
        return draw(renderer, program, layer, matrices.modelView(), openGlProjection, renderLists, pass, camera, indexedRenderingEnabled, null);
    }

    public static void drawShadow(AvelSodiumChunkRenderer renderer, ChunkRenderMatrices matrices, ChunkRenderListIterable renderLists, TerrainRenderPass pass, CameraTransform camera, boolean indexedRenderingEnabled, MultiDrawBatch shadowBatch) {
        TerrainLayer layer = terrainLayerOf(pass);
        AvelTerrainProgram program = findUsableProgram(layer);
        if (program != null) {
            draw(renderer, program, layer, matrices.modelView(), matrices.projection(), renderLists, pass, camera, indexedRenderingEnabled, shadowBatch);
        }
    }

    public static ChaosGpuVertexInput createVertexInput(GpuBuffer geometry) {
        ChaosGpuExecutor executor = ChaosGpu.executor();
        return AvelHostVertexInputs.create(executor, VERTEX_INPUT_LABEL, AvelSodiumChunkVertex.INSTANCE.getVertexFormat(), executor.foreignBuffer(geometry), 0L, null, null, 0L, null);
    }

    static boolean isPackProgramBound() {
        return activeProgram != null;
    }

    static void selectSectionTransform(AvelChunkTransform transform) {
        DRAW_LIST.selectTransform(transform);
    }

    private static void applySectionTransform(AvelChunkTransform transform) {
        if (AvelChunkDrawTransform.selectSection(transform)) activeProgram.setMatrices(modelView, projection);
    }

    private static AvelTerrainProgram findUsableProgram(TerrainLayer layer) {
        if (isPackProgramBound() || DrawBackend.BACKEND == DrawBackend.OPENGL || !AvelSodiumCompat.usesExtendedVertexFormat()) {
            return null;
        }
        AvelRuntime runtime = AvelWorld.runtime();
        if (!runtime.isActive()) return null;
        AvelTerrainProgram program = runtime.terrainProgram(layer);
        if (program == null || PROGRAMS_THAT_FAILED_TO_BIND.contains(program)) return null;
        return program;
    }

    private static boolean draw(AvelSodiumChunkRenderer renderer, AvelTerrainProgram program, TerrainLayer layer, Matrix4fc drawModelView, Matrix4fc drawProjection, ChunkRenderListIterable renderLists, TerrainRenderPass pass, CameraTransform camera, boolean indexedRenderingEnabled, MultiDrawBatch shadowBatch) {
        RenderPipeline sodiumPipeline = renderer.avel$pipeline(pass);
        ChaosGpuRenderState hostState = AvelHostPipelines.renderState(sodiumPipeline);
        if (hostState == null) return false;
        ChaosGpuExecutor executor = ChaosGpu.executor();
        activeProgram = program;
        try {
            DRAW_LIST.clear(pass.isTranslucent());
            collectRegions(renderer, renderLists, pass, camera, pass.isTranslucent() && indexedRenderingEnabled, shadowBatch);
        } finally {
            activeProgram = null;
            collectingBatch = null;
        }
        executor.captureHostState(HOST_STATE_BEFORE_DRAW, DRAW_HOST_STATE);
        String[] passLabels = shadowBatch == null ? CAMERA_PASS_LABELS : SHADOW_PASS_LABELS;
        ChaosGpuRenderPass renderPass = executor.beginRenderPass(passLabels[layer.ordinal()]);
        try {
            renderPass.retainRenderTarget();
            program.bind(renderPass, VERTEX_LAYOUT, hostState.blend(), AvelHostPipelines.geometryState(sodiumPipeline));
            ChaosGpuPipeline pipeline = program.pipeline(VERTEX_LAYOUT);
            writeTexCoordShrink(executor, renderPass, pipeline.uniform(AvelVertexLayouts.UNIFORM_SODIUM_TEX_COORD_SHRINK));
            activeProgram = program;
            modelView = drawModelView;
            projection = drawProjection;
            program.setMatrices(modelView, projection);
            int maxElementCount = DRAW_LIST.maxElementCount();
            ChaosGpuBuffer sharedIndices = maxElementCount > 0 ? executor.foreignBuffer(renderer.avel$sharedIndices(maxElementCount)) : null;
            DRAW_LIST.draw(executor, renderPass, sharedIndices, pipeline.uniform(AvelVertexLayouts.UNIFORM_SODIUM_REGION_OFFSETS), TRANSFORM_SELECTOR);
            return true;
        } catch (RuntimeException exception) {
            PROGRAMS_THAT_FAILED_TO_BIND.add(program);
            Avel.LOGGER.error("Pack terrain program for Sodium layer {} failed to draw; Sodium keeps drawing it", layer, exception);
            return false;
        } finally {
            AvelChunkDrawTransform.selectSection(null);
            activeProgram = null;
            modelView = null;
            projection = null;
            program.unbind();
            renderPass.close();
            executor.restoreHostState(HOST_STATE_BEFORE_DRAW);
        }
    }

    private static void collectRegions(AvelSodiumChunkRenderer renderer, ChunkRenderListIterable renderLists, TerrainRenderPass pass, CameraTransform camera, boolean useIndexedTessellation, MultiDrawBatch shadowBatch) {
        Iterator<ChunkRenderList> iterator = renderLists.iterator(pass.isTranslucent());
        while (iterator.hasNext()) {
            ChunkRenderList renderList = iterator.next();
            RenderRegion region = renderList.getRegion();
            SectionRenderDataStorage storage = region.getStorage(pass);
            RenderRegion.DeviceResources resources = region.getResources();
            if (storage == null || resources == null) continue;
            MultiDrawBatch batch = shadowBatch == null ? region.getCachedBatch(pass) : renderer.avel$fillCommands(shadowBatch, region, storage, renderList, camera, pass, useIndexedTessellation);
            if (batch.isEmpty()) continue;
            GpuBuffer geometry = resources.getGeometryBuffer();
            DRAW_LIST.beginRegion(geometry, ((AvelSodiumRegion) region).avel$vertexInput(geometry), useIndexedTessellation ? resources.getIndexBuffer() : null, useIndexedTessellation ? 0 : batch.getMaxElementCount(), (float) (region.getOriginX() - camera.intX - camera.fracX), (float) (region.getOriginY() - camera.intY - camera.fracY), (float) (region.getOriginZ() - camera.intZ - camera.fracZ));
            collectingBatch = batch;
            if (!AvelSodiumSectionDraws.drawTransformed(batch, batch.size, COMMAND_RANGE_COLLECTOR)) {
                collectCommandRange(0, batch.size);
            }
        }
    }

    private static void collectCommandRange(int firstCommand, int commandCount) {
        if (collectingBatch instanceof VKIndirectDrawBatch) {
            DRAW_LIST.addIndirectCommands(((VKIndirectDrawBatchAccessor) collectingBatch).avel$getPCommands(), firstCommand, commandCount);
        } else {
            DRAW_LIST.addMultiDrawCommands(((VKMultiDrawBatchAccessor) collectingBatch).avel$getPCommands(), firstCommand, commandCount);
        }
    }

    private static void writeTexCoordShrink(ChaosGpuExecutor executor, ChaosGpuRenderPass renderPass, int uniform) {
        if (uniform < 0) return;
        ChaosGpuTexture atlas = executor.minecraftTexture(TextureAtlas.LOCATION_BLOCKS);
        double subTexelPrecision = 1 << GPULimits.getSubTexelPrecisionBits();
        renderPass.uniformFloat2(uniform, (float) (SUB_TEXEL_OFFSET - 1.0 / atlas.width() / subTexelPrecision), (float) (SUB_TEXEL_OFFSET - 1.0 / atlas.height() / subTexelPrecision));
    }

    private static TerrainLayer terrainLayerOf(TerrainRenderPass pass) {
        if (pass.isTranslucent()) return TerrainLayer.TRANSLUCENT;
        if (pass.supportsFragmentDiscard()) return TerrainLayer.CUTOUT_MIPPED;
        return TerrainLayer.SOLID;
    }

    private static String[] createPassLabels(String prefix) {
        TerrainLayer[] layers = TerrainLayer.values();
        String[] labels = new String[layers.length];
        for (TerrainLayer layer : layers) labels[layer.ordinal()] = prefix + layer.name().toLowerCase(Locale.ROOT);
        return labels;
    }
}
