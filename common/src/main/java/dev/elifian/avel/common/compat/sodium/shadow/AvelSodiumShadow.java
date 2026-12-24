package dev.elifian.avel.common.compat.sodium.shadow;

import dev.elifian.avel.common.mixin.compat.sodium.access.RenderSectionManagerAccessor;
import dev.elifian.avel.common.mixin.compat.sodium.access.SodiumWorldRendererAccessor;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.shadow.AvelShadowCasterBounds;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowReuse;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumChunkRenderer;
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumTerrain;
//$$ import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
//$$ import net.caffeinemc.mods.sodium.client.gpu.device.batch.VKMultiDrawBatch;
//#elseif MC >= 1.21.1
import java.util.ArrayDeque;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gl.device.RenderDevice;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
//#endif
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.SortBehavior;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
//#else
//$$ import me.jellysquid.mods.sodium.client.gl.device.CommandList;
//$$ import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
//$$ import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderMatrices;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderer;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//$$ import me.jellysquid.mods.sodium.client.render.viewport.CameraTransform;
//#endif

public final class AvelSodiumShadow {
    private static final TerrainRenderPass[] OPAQUE_PASSES = {DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT};
    private static final TerrainRenderPass[] TRANSLUCENT_PASSES = {DefaultTerrainRenderPasses.TRANSLUCENT};
    private static final AvelShadowSectionCollector VISIBLE_SECTIONS = new AvelShadowSectionCollector();
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();

    private static RenderSectionManagerAccessor collectedSectionManager;
    private static ChunkRenderer chunkRenderer;
    private static ChunkRenderMatrices shadowMatrices;
    private static CameraTransform camera;
//#if MC < 26.3
    private static boolean isDrawingShadow;
//#endif

    private AvelSodiumShadow() {
    }

    public static boolean beginShadowPass(Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        endShadowPass();
        RenderSectionManagerAccessor sectionManager = findSectionManager();
        if (sectionManager == null) return false;
        if (sectionManager != collectedSectionManager) {
            collectedSectionManager = sectionManager;
            VISIBLE_SECTIONS.forgetCollection();
        }
        VISIBLE_SECTIONS.collectSectionsInShadowFrustum(sectionManager.getRegions().getLoadedRegions(), modelView, projection, cameraX, cameraY, cameraZ, bounds);
        captureDrawState(sectionManager, modelView, projection, cameraX, cameraY, cameraZ);
        return true;
    }

    public static void forgetLevel() {
        collectedSectionManager = null;
        VISIBLE_SECTIONS.forgetCollection();
    }

    public static void drawOpaqueLayers(int regionHalf) {
        drawPasses(OPAQUE_PASSES, regionHalf);
    }

    public static void drawTranslucentLayer() {
        drawPasses(TRANSLUCENT_PASSES, AvelTerrainBackend.ALL_SHADOW_REGIONS);
    }

    public static void endShadowPass() {
        chunkRenderer = null;
        shadowMatrices = null;
        camera = null;
    }

    public static void forgetSection(RenderSection section) {
        if (!VISIBLE_SECTIONS.isInCollectedFrustum(section)) return;
        AvelShadowReuse.onTerrainChanged();
        VISIBLE_SECTIONS.forgetCollection();
    }

    private static RenderSectionManagerAccessor findSectionManager() {
        SodiumWorldRenderer worldRenderer = SodiumWorldRenderer.instanceNullable();
        if (worldRenderer == null) return null;
        RenderSectionManager sectionManager = ((SodiumWorldRendererAccessor) worldRenderer).getRenderSectionManager();
        return (RenderSectionManagerAccessor) sectionManager;
    }

    private static void captureDrawState(RenderSectionManagerAccessor sectionManager, Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ) {
        chunkRenderer = sectionManager.getChunkRenderer();
        shadowMatrices = new ChunkRenderMatrices(PROJECTION.set(projection), MODEL_VIEW.set(modelView));
        camera = new CameraTransform(cameraX, cameraY, cameraZ);
//#if MC >= 1.21.1
        usesIndexedTranslucency = sectionManager.getSortBehavior() != SortBehavior.OFF;
//#endif
    }

//#if MC >= 1.21.1
    private static final int SHADOW_BATCH_CAPACITY = ModelQuadFacing.COUNT * RenderRegion.REGION_SIZE + 1;

    private static boolean usesIndexedTranslucency;
    private static MultiDrawBatch shadowCommandBatch;
//#endif

//#if MC >= 26.3
    //$$ private static void drawPasses(TerrainRenderPass[] passes, int regionHalf) {
        //$$ if (chunkRenderer == null || !VISIBLE_SECTIONS.hasVisibleSections(regionHalf)) return;
        //$$ for (TerrainRenderPass pass : passes) {
            //$$ AvelSodiumTerrain.drawShadow((AvelSodiumChunkRenderer) chunkRenderer, shadowMatrices, VISIBLE_SECTIONS.visibleRenderLists(regionHalf), pass, camera, usesIndexedTranslucency, shadowCommandBatch());
        //$$ }
    //$$ }
//$$
    //$$ private static MultiDrawBatch shadowCommandBatch() {
        //$$ if (shadowCommandBatch == null) shadowCommandBatch = new VKMultiDrawBatch(SHADOW_BATCH_CAPACITY);
        //$$ return shadowCommandBatch;
    //$$ }
//#else
    private static void drawPasses(TerrainRenderPass[] passes, int regionHalf) {
        if (chunkRenderer == null || !VISIBLE_SECTIONS.hasVisibleSections(regionHalf)) return;
        RenderDevice.enterManagedCode();
        isDrawingShadow = true;
        try {
            CommandList commandList = RenderDevice.INSTANCE.createCommandList();
            for (TerrainRenderPass pass : passes) drawPass(commandList, pass, regionHalf);
            commandList.flush();
        } finally {
            isDrawingShadow = false;
            RenderDevice.exitManagedCode();
        }
    }

    public static boolean isDrawingShadow() {
        return isDrawingShadow;
    }

    public static boolean shouldCullBlockFaces(boolean isSodiumFaceCullingEnabled) {
        return isSodiumFaceCullingEnabled && !isDrawingShadow;
    }
//#endif

//#if MC < 26.3 && MC >= 1.21.1
    private static void drawPass(CommandList commandList, TerrainRenderPass pass, int regionHalf) {
        chunkRenderer.render(shadowMatrices, commandList, VISIBLE_SECTIONS.visibleRenderLists(regionHalf), pass, camera, usesIndexedTranslucency);
    }
//#elseif MC < 26.3
    //$$ private static void drawPass(CommandList commandList, TerrainRenderPass pass, int regionHalf) {
        //$$ chunkRenderer.render(shadowMatrices, commandList, VISIBLE_SECTIONS.visibleRenderLists(regionHalf), pass, camera);
    //$$ }
//#endif

//#if MC >= 1.21.1 && MC < 26.3
    public static MultiDrawBatch clearedShadowCommandBatch() {
        if (shadowCommandBatch == null) shadowCommandBatch = new MultiDrawBatch(SHADOW_BATCH_CAPACITY);
        shadowCommandBatch.clear();
        return shadowCommandBatch;
    }

    public static void queueBuildsOfShadowSections(Map<TaskQueueType, ArrayDeque<RenderSection>> taskLists) {
        VISIBLE_SECTIONS.queueBuildsOfSectionsAwaitingBuild(taskLists);
    }
//#endif
}
