package dev.elifian.avel.common.runtime.shadow;

import dev.elifian.avel.common.mixin.access.LevelRendererInvoker;
import dev.elifian.avel.common.mixin.access.ViewAreaAccessor;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
//#if MC >= 1.21.1
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//#else
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import dev.elifian.avel.common.Avel;
//$$ import java.lang.invoke.MethodHandle;
//$$ import java.lang.invoke.MethodHandles;
//$$ import java.lang.reflect.Constructor;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
//$$ import net.minecraft.core.Direction;
//#endif
//#if MC >= 26.3
//$$ import net.minecraft.client.RotatingSectionStorage;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
//$$ import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
//#else
import java.util.Set;
import net.minecraft.client.renderer.RenderType;
//#endif

public final class AvelVanillaTerrain {
    private static final float SECTION_SIZE = 16.0f;
    private static final float MODEL_OVERHANG_PAST_SECTION = 1.125f;
//#if MC < 26.3
    private static final Matrix4f PROJECTION = new Matrix4f();
//#endif
    private static final Matrix4f SHADOW_CLIP = new Matrix4f();
    private static final FrustumIntersection SHADOW_FRUSTUM = new FrustumIntersection();
    private static final BlockPos.MutableBlockPos SECTION_ORIGIN = new BlockPos.MutableBlockPos();
//#if MC >= 1.21.1 && MC < 26.3
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
//#endif
//#if MC >= 1.21.1
    private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> SHADOW_SECTIONS = new ObjectArrayList<>();
    private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> CAMERA_SECTIONS = new ObjectArrayList<>();
//#else
    //$$ private static final PoseStack POSE = new PoseStack();
    //$$ private static final MethodHandle NEW_RENDER_CHUNK_INFO = findRenderChunkInfoConstructorBySignature();
    //$$ private static final ObjectArrayList<Object> SHADOW_SECTIONS = new ObjectArrayList<>();
    //$$ private static final ObjectArrayList<Object> CAMERA_SECTIONS = new ObjectArrayList<>();
    //$$ private static ChunkRenderDispatcher.RenderChunk[] gridOfReusedInfos;
    //$$ private static Object[] reusedInfos;
//#endif
    private static boolean isShadowPass;
    private static AvelShadowCasterBounds shadowCasterBounds;

    private AvelVanillaTerrain() {
    }

    public static void beginShadow(Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ, AvelShadowCasterBounds bounds) {
        SHADOW_SECTIONS.clear();
        ViewArea area = renderer().avel$viewArea();
//#if MC < 1.21.1
        //$$ if (NEW_RENDER_CHUNK_INFO == null) return;
//#endif
        isShadowPass = true;
        if (area == null) return;
        shadowCasterBounds = bounds;
        SHADOW_FRUSTUM.set(projection.mul(modelView, SHADOW_CLIP));
//#if MC >= 26.3
        //$$ collectShadowSections(area, modelView, camX, camY, camZ);
//#else
        collectShadowSections(area, camX, camY, camZ);
//#endif
    }

    public static void endShadow() {
        isShadowPass = false;
        SHADOW_SECTIONS.clear();
    }

    private static boolean isInShadowFrustum(BlockPos sectionOrigin, double camX, double camY, double camZ) {
        float x = (float) (sectionOrigin.getX() - camX);
        float y = (float) (sectionOrigin.getY() - camY);
        float z = (float) (sectionOrigin.getZ() - camZ);
        float minX = x - MODEL_OVERHANG_PAST_SECTION;
        float minY = y - MODEL_OVERHANG_PAST_SECTION;
        float minZ = z - MODEL_OVERHANG_PAST_SECTION;
        float maxX = x + SECTION_SIZE + MODEL_OVERHANG_PAST_SECTION;
        float maxY = y + SECTION_SIZE + MODEL_OVERHANG_PAST_SECTION;
        float maxZ = z + SECTION_SIZE + MODEL_OVERHANG_PAST_SECTION;
        return shadowCasterBounds.contains(SHADOW_FRUSTUM, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** Visits the block entities the section's compiled mesh leaves to their renderers; false before it is compiled. Render thread. */
    public static boolean forEachBlockEntity(int x, int y, int z, Consumer<BlockEntity> action) {
        ViewArea area = renderer().avel$viewArea();
        if (area == null) return false;
        List<BlockEntity> blockEntities = renderableBlockEntities(area, SECTION_ORIGIN.set(SectionPos.sectionToBlockCoord(x), SectionPos.sectionToBlockCoord(y), SectionPos.sectionToBlockCoord(z)));
        if (blockEntities == null) return false;
        blockEntities.forEach(action);
        return true;
    }

    private static LevelRendererInvoker renderer() {
        return (LevelRendererInvoker) AvelWorldFrame.frameInput().levelRenderer;
    }

//#if MC < 26.3
    /** Visits the block entities vanilla draws regardless of their section, which section lists leave out; render thread. */
    public static void forEachGlobalBlockEntity(Consumer<BlockEntity> action) {
        Set<BlockEntity> globalBlockEntities = renderer().avel$globalBlockEntities();
        synchronized (globalBlockEntities) {
            globalBlockEntities.forEach(action);
        }
    }

    private static void drawWithoutConsumingTranslucentResort(LevelRendererInvoker renderer, RenderType layer, Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ) {
        double resortX = renderer.avel$xTransparentOld();
        double resortY = renderer.avel$yTransparentOld();
        double resortZ = renderer.avel$zTransparentOld();
        setLastTranslucentResortPosition(renderer, camX, camY, camZ);
        try {
            draw(renderer, layer, modelView, projection, camX, camY, camZ);
        } finally {
            setLastTranslucentResortPosition(renderer, resortX, resortY, resortZ);
        }
    }

    private static void setLastTranslucentResortPosition(LevelRendererInvoker renderer, double x, double y, double z) {
        renderer.avel$setXTransparentOld(x);
        renderer.avel$setYTransparentOld(y);
        renderer.avel$setZTransparentOld(z);
    }
//#endif

//#if MC < 26.3 && MC >= 1.21.1
    private static void draw(LevelRendererInvoker renderer, RenderType layer, Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ) {
        renderer.avel$renderSectionLayer(layer, camX, camY, camZ, MODEL_VIEW.set(modelView), PROJECTION.set(projection));
    }

    public static void renderLayer(RenderType layer, Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ) {
        LevelRendererInvoker renderer = renderer();
        if (!isShadowPass) {
            draw(renderer, layer, modelView, projection, camX, camY, camZ);
            return;
        }
        ObjectArrayList<SectionRenderDispatcher.RenderSection> sections = renderer.avel$visibleSections();
        CAMERA_SECTIONS.addAll(sections);
        sections.clear();
        sections.addAll(SHADOW_SECTIONS);
        try {
            drawWithoutConsumingTranslucentResort(renderer, layer, modelView, projection, camX, camY, camZ);
        } finally {
            sections.clear();
            sections.addAll(CAMERA_SECTIONS);
            CAMERA_SECTIONS.clear();
        }
    }
//#elseif MC < 26.3
    //$$ private static void draw(LevelRendererInvoker renderer, RenderType layer, Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ) {
        //$$ POSE.last().pose().set(modelView);
        //$$ renderer.avel$renderChunkLayer(layer, POSE, camX, camY, camZ, PROJECTION.set(projection));
    //$$ }
//$$
    //$$ public static void renderLayer(RenderType layer, Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ) {
        //$$ LevelRendererInvoker renderer = renderer();
        //$$ if (!isShadowPass) {
            //$$ draw(renderer, layer, modelView, projection, camX, camY, camZ);
            //$$ return;
        //$$ }
        //$$ ObjectArrayList<Object> sections = renderer.avel$renderChunksInFrustum();
        //$$ CAMERA_SECTIONS.addAll(sections);
        //$$ sections.clear();
        //$$ sections.addAll(SHADOW_SECTIONS);
        //$$ try {
            //$$ drawWithoutConsumingTranslucentResort(renderer, layer, modelView, projection, camX, camY, camZ);
        //$$ } finally {
            //$$ sections.clear();
            //$$ sections.addAll(CAMERA_SECTIONS);
            //$$ CAMERA_SECTIONS.clear();
        //$$ }
    //$$ }
//#endif

//#if MC >= 26.3
    //$$ public static boolean isShadowPass() {
        //$$ return isShadowPass;
    //$$ }
//$$
    //$$ public static ChunkSectionsToRender prepareShadowDraws(Matrix4fc modelView, boolean respectTranslucentOrder) {
        //$$ ObjectArrayList<SectionRenderDispatcher.RenderSection> sections = renderer().avel$visibleSections();
        //$$ CAMERA_SECTIONS.addAll(sections);
        //$$ sections.clear();
        //$$ sections.addAll(SHADOW_SECTIONS);
        //$$ try {
            //$$ LevelRenderer levelRenderer = Minecraft.getInstance().levelRenderer;
            //$$ return levelRenderer.isChunkRenderingUsingMultiDrawIndirect() ? levelRenderer.prepareChunkRendersIndirect(modelView, respectTranslucentOrder) : levelRenderer.prepareChunkRenders(modelView, respectTranslucentOrder);
        //$$ } finally {
            //$$ sections.clear();
            //$$ sections.addAll(CAMERA_SECTIONS);
            //$$ CAMERA_SECTIONS.clear();
        //$$ }
    //$$ }
//#else
//#endif

//#if MC >= 26.3
    //$$ private static void collectShadowSections(ViewArea area, Matrix4fc modelView, double camX, double camY, double camZ) {
        //$$ RotatingSectionStorage<SectionRenderDispatcher.RenderSection> sections = ((ViewAreaAccessor) area).avel$sections();
        //$$ SectionPos center = sections.centerSectionPos();
        //$$ int radius = sections.radius();
        //$$ int stepX = towardsLight(modelView.m02());
        //$$ int stepY = towardsLight(modelView.m12());
        //$$ int stepZ = towardsLight(modelView.m22());
        //$$ float columnMinY = (float) (SectionPos.sectionToBlockCoord(sections.minY()) - camY) - MODEL_OVERHANG_PAST_SECTION;
        //$$ float columnMaxY = (float) (SectionPos.sectionToBlockCoord(sections.maxY() + 1) - camY) + MODEL_OVERHANG_PAST_SECTION;
        //$$ for (int column = 0, x = center.x() - stepX * radius; column <= 2 * radius; column++, x += stepX) {
            //$$ float minX = (float) (SectionPos.sectionToBlockCoord(x) - camX) - MODEL_OVERHANG_PAST_SECTION;
            //$$ float maxX = minX + SECTION_SIZE + 2.0f * MODEL_OVERHANG_PAST_SECTION;
            //$$ for (int row = 0, z = center.z() - stepZ * radius; row <= 2 * radius; row++, z += stepZ) {
                //$$ float minZ = (float) (SectionPos.sectionToBlockCoord(z) - camZ) - MODEL_OVERHANG_PAST_SECTION;
                //$$ float maxZ = minZ + SECTION_SIZE + 2.0f * MODEL_OVERHANG_PAST_SECTION;
                //$$ if (shadowCasterBounds.contains(SHADOW_FRUSTUM, minX, columnMinY, minZ, maxX, columnMaxY, maxZ)) {
                    //$$ collectShadowColumn(sections, x, z, stepY, camX, camY, camZ);
                //$$ }
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private static int towardsLight(float viewDepthPerBlock) {
        //$$ return viewDepthPerBlock > 0.0f ? -1 : 1;
    //$$ }
//$$
    //$$ private static void collectShadowColumn(RotatingSectionStorage<SectionRenderDispatcher.RenderSection> sections, int x, int z, int stepY, double camX, double camY, double camZ) {
        //$$ int firstY = stepY > 0 ? sections.minY() : sections.maxY();
        //$$ for (int y = firstY; y >= sections.minY() && y <= sections.maxY(); y += stepY) {
            //$$ SectionRenderDispatcher.RenderSection section = sections.getValue(x, y, z);
            //$$ if (section != null && section.getSectionMesh().hasRenderableLayers() && isInShadowFrustum(section.getRenderOrigin(), camX, camY, camZ)) {
                //$$ SHADOW_SECTIONS.add(section);
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private static @Nullable List<BlockEntity> renderableBlockEntities(ViewArea area, BlockPos sectionOrigin) {
        //$$ SectionRenderDispatcher.RenderSection section = area.getRenderSectionAt(sectionOrigin);
        //$$ if (section == null || section.getSectionMesh() == CompiledSectionMesh.UNCOMPILED) return null;
        //$$ return section.getSectionMesh().getRenderableBlockEntities();
    //$$ }
//#elseif MC >= 1.21.1
    private static void collectShadowSections(ViewArea area, double camX, double camY, double camZ) {
        for (SectionRenderDispatcher.RenderSection section : area.sections) {
            boolean hasGeometry = !section.getCompiled().hasNoRenderableLayers();
            if (hasGeometry && isInShadowFrustum(section.getOrigin(), camX, camY, camZ)) SHADOW_SECTIONS.add(section);
        }
    }

    private static @Nullable List<BlockEntity> renderableBlockEntities(ViewArea area, BlockPos sectionOrigin) {
        SectionRenderDispatcher.RenderSection section = ((ViewAreaAccessor) area).avel$getRenderSectionAt(sectionOrigin);
        if (section == null || section.getCompiled() == SectionRenderDispatcher.CompiledSection.UNCOMPILED) return null;
        return section.getCompiled().getRenderableBlockEntities();
    }
//#else
    //$$ private static void collectShadowSections(ViewArea area, double camX, double camY, double camZ) {
        //$$ ChunkRenderDispatcher.RenderChunk[] grid = area.chunks;
        //$$ if (gridOfReusedInfos != grid) {
            //$$ gridOfReusedInfos = grid;
            //$$ reusedInfos = new Object[grid.length];
        //$$ }
        //$$ for (int i = 0; i < grid.length; i++) {
            //$$ ChunkRenderDispatcher.RenderChunk chunk = grid[i];
            //$$ boolean hasGeometry = !chunk.getCompiledChunk().hasNoRenderableLayers();
            //$$ if (hasGeometry && isInShadowFrustum(chunk.getOrigin(), camX, camY, camZ)) {
                //$$ SHADOW_SECTIONS.add(reusedInfo(i, chunk));
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private static @Nullable List<BlockEntity> renderableBlockEntities(ViewArea area, BlockPos sectionOrigin) {
        //$$ ChunkRenderDispatcher.RenderChunk chunk = ((ViewAreaAccessor) area).avel$getRenderChunkAt(sectionOrigin);
        //$$ if (chunk == null || chunk.getCompiledChunk() == ChunkRenderDispatcher.CompiledChunk.UNCOMPILED) return null;
        //$$ return chunk.getCompiledChunk().getRenderableBlockEntities();
    //$$ }
//#endif

//#if MC < 1.21.1
    //$$ private static Object reusedInfo(int gridIndex, ChunkRenderDispatcher.RenderChunk chunk) {
        //$$ Object info = reusedInfos[gridIndex];
        //$$ if (info == null) {
            //$$ info = newRenderChunkInfo(chunk);
            //$$ reusedInfos[gridIndex] = info;
        //$$ }
        //$$ return info;
    //$$ }
//$$
    //$$ private static Object newRenderChunkInfo(ChunkRenderDispatcher.RenderChunk chunk) {
        //$$ try {
            //$$ return NEW_RENDER_CHUNK_INFO.invoke(chunk, (Direction) null, 0);
        //$$ } catch (Throwable e) {
            //$$ throw new IllegalStateException("Cannot create a LevelRenderer.RenderChunkInfo", e);
        //$$ }
    //$$ }
//$$
    //$$ private static MethodHandle findRenderChunkInfoConstructorBySignature() {
        //$$ for (Class<?> type : LevelRenderer.class.getDeclaredClasses()) {
            //$$ for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                //$$ if (isRenderChunkInfoConstructor(constructor)) return unreflectOrWarn(constructor);
            //$$ }
        //$$ }
        //$$ Avel.LOGGER.warn("Vanilla shadow terrain falls back to the camera's sections: no RenderChunkInfo");
        //$$ return null;
    //$$ }
//$$
    //$$ private static boolean isRenderChunkInfoConstructor(Constructor<?> constructor) {
        //$$ Class<?>[] parameters = constructor.getParameterTypes();
        //$$ return parameters.length == 3 && parameters[0] == ChunkRenderDispatcher.RenderChunk.class && parameters[1] == Direction.class && parameters[2] == int.class;
    //$$ }
//$$
    //$$ private static MethodHandle unreflectOrWarn(Constructor<?> constructor) {
        //$$ try {
            //$$ constructor.setAccessible(true);
            //$$ return MethodHandles.lookup().unreflectConstructor(constructor);
        //$$ } catch (ReflectiveOperationException | RuntimeException e) {
            //$$ Avel.LOGGER.warn("Vanilla shadow terrain falls back to the camera's sections", e);
            //$$ return null;
        //$$ }
    //$$ }
//#endif
}
