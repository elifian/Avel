package dev.elifian.avel.common.compat.sodium.shadow;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.shadow.AvelShadowCasterBounds;
import java.util.ArrayList;
import java.util.List;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
//#if MC >= 26.3
//$$ import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
//#endif
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionFlags;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionFlags;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
//#endif
//#if MC >= 1.21.1 && MC < 26.3
import java.util.ArrayDeque;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateTypes;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
//#endif

final class AvelShadowSectionCollector {
    private static final float SECTION_SIZE = 16.0f;
    private static final float MODEL_OVERHANG_PAST_SECTION = 1.125f;
    private static final float REUSE_MARGIN = 4.0f;
    private static final float BOX_MARGIN = MODEL_OVERHANG_PAST_SECTION + REUSE_MARGIN;
    private static final int FRUSTUM_PLANE_COUNT = 6;
    private static final int FRUSTUM_CORNER_COUNT = 8;
    private static final float REGION_SIZE_X = RenderRegion.REGION_WIDTH * SECTION_SIZE;
    private static final float REGION_SIZE_Y = RenderRegion.REGION_HEIGHT * SECTION_SIZE;
    private static final float REGION_SIZE_Z = RenderRegion.REGION_LENGTH * SECTION_SIZE;
    private static final int HAS_BLOCK_GEOMETRY = 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY;
    private static final int UNUSED_FRAME = 0;
//#if MC >= 1.21.1 && MC < 26.3
    private static final boolean ARE_SECTIONS_ADDED_IN_DRAW_ORDER = true;
//#endif
//#if MC >= 1.21.1 && MC < 26.3
    private static final int NO_PENDING_UPDATE = 0;
//#endif

    private final Matrix4f shadowClipMatrix = new Matrix4f();
    private final FrustumIntersection shadowFrustum = new FrustumIntersection();
    private final List<ChunkRenderList> visibleRenderLists = new ArrayList<>();
    private final ChunkRenderListIterable visibleRenderListIterable = isReversed -> this.visibleRenderLists.iterator();
    private final List<ChunkRenderList> firstHalfRenderLists = new ArrayList<>();
    private final ChunkRenderListIterable firstHalfIterable = isReversed -> this.firstHalfRenderLists.iterator();
    private final List<ChunkRenderList> secondHalfRenderLists = new ArrayList<>();
    private final ChunkRenderListIterable secondHalfIterable = isReversed -> this.secondHalfRenderLists.iterator();
//#if MC >= 1.21.1 && MC < 26.3
    private final List<RenderSection> sectionsAwaitingBuild = new ArrayList<>();
//#endif
    private final Vector4f[] collectedFrustumPlanes = new Vector4f[FRUSTUM_PLANE_COUNT];
    private final Vector3f frustumCorner = new Vector3f();
    private double cameraX;
    private double cameraY;
    private double cameraZ;
    private AvelShadowCasterBounds bounds;
    private boolean isCollectionReusable;

    AvelShadowSectionCollector() {
        for (int plane = 0; plane < FRUSTUM_PLANE_COUNT; plane++) this.collectedFrustumPlanes[plane] = new Vector4f();
    }

    void collectSectionsInShadowFrustum(Iterable<RenderRegion> regions, Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        projection.mul(modelView, this.shadowClipMatrix);
        if (AvelRuntimeManager.get().setting(AvelConfig.SHADOW_SECTION_CACHE) && canReuseCollection(cameraX, cameraY, cameraZ, bounds)) {
            return;
        }
        this.shadowFrustum.set(this.shadowClipMatrix);
        rememberCollectedFrustum(cameraX, cameraY, cameraZ, bounds);
        this.visibleRenderLists.clear();
        this.firstHalfRenderLists.clear();
        this.secondHalfRenderLists.clear();
//#if MC >= 1.21.1 && MC < 26.3
        this.sectionsAwaitingBuild.clear();
//#endif
        for (RenderRegion region : regions) {
            if (isRegionInShadowFrustum(region)) collectRegionSections(region);
        }
        this.isCollectionReusable = true;
    }

    void forgetCollection() {
        this.isCollectionReusable = false;
    }

    boolean hasVisibleSections(int regionHalf) {
        return !renderLists(regionHalf).isEmpty();
    }

    ChunkRenderListIterable visibleRenderLists(int regionHalf) {
        return switch (regionHalf) {
            case AvelTerrainBackend.FIRST_SHADOW_REGION_HALF -> this.firstHalfIterable;
            case AvelTerrainBackend.SECOND_SHADOW_REGION_HALF -> this.secondHalfIterable;
            default -> this.visibleRenderListIterable;
        };
    }

    boolean isInCollectedFrustum(RenderSection section) {
        return this.bounds == null || isSectionInShadowFrustum(section);
    }

    private List<ChunkRenderList> renderLists(int regionHalf) {
        return switch (regionHalf) {
            case AvelTerrainBackend.FIRST_SHADOW_REGION_HALF -> this.firstHalfRenderLists;
            case AvelTerrainBackend.SECOND_SHADOW_REGION_HALF -> this.secondHalfRenderLists;
            default -> this.visibleRenderLists;
        };
    }

    private boolean canReuseCollection(double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        if (!this.isCollectionReusable || !bounds.equals(this.bounds)) return false;
        float offsetX = (float) (cameraX - this.cameraX);
        float offsetY = (float) (cameraY - this.cameraY);
        float offsetZ = (float) (cameraZ - this.cameraZ);
        if (offsetX * offsetX + offsetY * offsetY + offsetZ * offsetZ > REUSE_MARGIN * REUSE_MARGIN) return false;
        return isFrustumInsideCollectedFrustum(offsetX, offsetY, offsetZ);
    }

    private boolean isFrustumInsideCollectedFrustum(float offsetX, float offsetY, float offsetZ) {
        for (int corner = 0; corner < FRUSTUM_CORNER_COUNT; corner++) {
            this.shadowClipMatrix.frustumCorner(corner, this.frustumCorner).add(offsetX, offsetY, offsetZ);
            for (Vector4f plane : this.collectedFrustumPlanes) {
                if (signedDistance(plane, this.frustumCorner) < -REUSE_MARGIN) return false;
            }
        }
        return true;
    }

    private void rememberCollectedFrustum(double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        this.cameraX = cameraX;
        this.cameraY = cameraY;
        this.cameraZ = cameraZ;
        this.bounds = bounds;
        for (int plane = 0; plane < FRUSTUM_PLANE_COUNT; plane++) {
            Vector4f equation = this.shadowClipMatrix.frustumPlane(plane, this.collectedFrustumPlanes[plane]);
            float normalLength = (float) Math.sqrt(equation.x * equation.x + equation.y * equation.y + equation.z * equation.z);
            equation.div(normalLength);
        }
    }

    private static float signedDistance(Vector4f plane, Vector3f point) {
        return plane.x * point.x + plane.y * point.y + plane.z * point.z + plane.w;
    }

    private void collectRegionSections(RenderRegion region) {
        ChunkRenderList shadowRenderList = null;
        for (int sectionIndex = 0; sectionIndex < RenderRegion.REGION_SIZE; sectionIndex++) {
            if (!isShadowVisible(region, sectionIndex)) continue;
            if (shadowRenderList == null) shadowRenderList = startShadowRenderList(region);
            addSection(shadowRenderList, region, sectionIndex);
        }
    }

    private boolean isRegionInShadowFrustum(RenderRegion region) {
        return isBoxInShadowFrustum(region.getOriginX(), region.getOriginY(), region.getOriginZ(), REGION_SIZE_X, REGION_SIZE_Y, REGION_SIZE_Z);
    }

    private boolean isSectionInShadowFrustum(RenderSection section) {
        return isBoxInShadowFrustum(section.getOriginX(), section.getOriginY(), section.getOriginZ(), SECTION_SIZE, SECTION_SIZE, SECTION_SIZE);
    }

    private boolean isBoxInShadowFrustum(int originX, int originY, int originZ, float sizeX, float sizeY, float sizeZ) {
        float minX = (float) (originX - this.cameraX);
        float minY = (float) (originY - this.cameraY);
        float minZ = (float) (originZ - this.cameraZ);
        float boxMinX = minX - BOX_MARGIN;
        float boxMinY = minY - BOX_MARGIN;
        float boxMinZ = minZ - BOX_MARGIN;
        float boxMaxX = minX + sizeX + BOX_MARGIN;
        float boxMaxY = minY + sizeY + BOX_MARGIN;
        float boxMaxZ = minZ + sizeZ + BOX_MARGIN;
        return this.bounds.contains(this.shadowFrustum, boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ);
    }

    private ChunkRenderList startShadowRenderList(RenderRegion region) {
        ChunkRenderList shadowRenderList = ((AvelShadowRenderRegion) region).avel$getShadowRenderList();
//#if MC >= 26.3
        //$$ shadowRenderList.reset(UNUSED_FRAME);
//#elseif MC >= 1.21.1
        shadowRenderList.reset(UNUSED_FRAME, ARE_SECTIONS_ADDED_IN_DRAW_ORDER);
//#else
        //$$ shadowRenderList.reset(UNUSED_FRAME);
//#endif
        this.visibleRenderLists.add(shadowRenderList);
        int regionHalf = (region.getChunkX() / RenderRegion.REGION_WIDTH + region.getChunkZ() / RenderRegion.REGION_LENGTH) & 1;
        renderLists(regionHalf).add(shadowRenderList);
        return shadowRenderList;
    }

//#if MC >= 26.3
    //$$ private boolean isShadowVisible(RenderRegion region, int sectionIndex) {
        //$$ if ((region.getSectionFlags(sectionIndex) & HAS_BLOCK_GEOMETRY) == 0) return false;
        //$$ return isBoxInShadowFrustum((region.getChunkX() + LocalSectionIndex.unpackX(sectionIndex)) << 4, (region.getChunkY() + LocalSectionIndex.unpackY(sectionIndex)) << 4, (region.getChunkZ() + LocalSectionIndex.unpackZ(sectionIndex)) << 4, SECTION_SIZE, SECTION_SIZE, SECTION_SIZE);
    //$$ }
//$$
    //$$ private static void addSection(ChunkRenderList shadowRenderList, RenderRegion region, int sectionIndex) {
        //$$ shadowRenderList.add(sectionIndex);
    //$$ }
//#elseif MC >= 1.21.1
    private boolean isShadowVisible(RenderRegion region, int sectionIndex) {
        RenderSection section = region.getSection(sectionIndex);
        if (section == null || !isSectionInShadowFrustum(section)) return false;
        if (section.getPendingUpdate() != NO_PENDING_UPDATE) this.sectionsAwaitingBuild.add(section);
        return (section.getFlags() & HAS_BLOCK_GEOMETRY) != 0;
    }

    private static void addSection(ChunkRenderList shadowRenderList, RenderRegion region, int sectionIndex) {
        shadowRenderList.add(sectionIndex, HAS_BLOCK_GEOMETRY);
    }

    void queueBuildsOfSectionsAwaitingBuild(Map<TaskQueueType, ArrayDeque<RenderSection>> taskLists) {
        for (RenderSection section : this.sectionsAwaitingBuild) {
            int pendingUpdate = section.getPendingUpdate();
            if (pendingUpdate == NO_PENDING_UPDATE || section.getRunningJob() != null || section.isDisposed()) continue;
            TaskQueueType queueType = ChunkUpdateTypes.getQueueType(pendingUpdate, TaskQueueType.ALWAYS_DEFER, TaskQueueType.ALWAYS_DEFER);
            ArrayDeque<RenderSection> queue = taskLists.get(queueType);
            if (queue.size() < queueType.queueSizeLimit() && !queue.contains(section)) queue.add(section);
        }
    }
//#else
    //$$ private boolean isShadowVisible(RenderRegion region, int sectionIndex) {
        //$$ RenderSection section = region.getSection(sectionIndex);
        //$$ return section != null && (section.getFlags() & HAS_BLOCK_GEOMETRY) != 0 && isSectionInShadowFrustum(section);
    //$$ }
//$$
    //$$ private static void addSection(ChunkRenderList shadowRenderList, RenderRegion region, int sectionIndex) {
        //$$ shadowRenderList.add(region.getSection(sectionIndex));
    //$$ }
//#endif
}
