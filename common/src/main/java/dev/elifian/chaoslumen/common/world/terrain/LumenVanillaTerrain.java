package dev.elifian.chaoslumen.common.world.terrain;

//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import dev.elifian.chaoslumen.common.ChaosLumen;
//$$ import java.lang.invoke.MethodHandle;
//$$ import java.lang.invoke.MethodHandles;
//$$ import java.lang.reflect.Constructor;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
//$$ import net.minecraft.core.Direction;
//#else
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//#endif
import dev.elifian.chaoslumen.common.mixin.render.client.LevelRendererInvoker;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.core.BlockPos;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class LumenVanillaTerrain {
    private static final float SECTION_SIZE = 16.0f;
    private static final float MODEL_OVERHANG_PAST_SECTION = 1.125f;
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f SHADOW_CLIP = new Matrix4f();
    private static final FrustumIntersection SHADOW_FRUSTUM = new FrustumIntersection();
//#if MC >= 1.21.1
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> SHADOW_SECTIONS =
            new ObjectArrayList<>();
    private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> CAMERA_SECTIONS =
            new ObjectArrayList<>();
//#else
    //$$ private static final PoseStack POSE = new PoseStack();
    //$$ private static final MethodHandle NEW_RENDER_CHUNK_INFO = findRenderChunkInfoConstructorBySignature();
    //$$ private static final ObjectArrayList<Object> SHADOW_SECTIONS = new ObjectArrayList<>();
    //$$ private static final ObjectArrayList<Object> CAMERA_SECTIONS = new ObjectArrayList<>();
    //$$ private static ChunkRenderDispatcher.RenderChunk[] gridOfReusedInfos;
    //$$ private static Object[] reusedInfos;
//#endif
    private static boolean isShadowPass;
    private static double maxShadowDistance;

    private LumenVanillaTerrain() {
    }

    public static void beginShadow(Matrix4fc modelView, Matrix4fc projection, double camX, double camY,
            double camZ, double maxDistance) {
        SHADOW_SECTIONS.clear();
        ViewArea area = renderer().chaoslumen$viewArea();
//#if MC < 1.21.1
        //$$ if (NEW_RENDER_CHUNK_INFO == null) {
            //$$ return;
        //$$ }
//#endif
        isShadowPass = true;
        if (area == null) {
            return;
        }
        maxShadowDistance = maxDistance;
        SHADOW_FRUSTUM.set(projection.mul(modelView, SHADOW_CLIP));
        collectShadowSections(area, camX, camY, camZ);
    }

    public static void endShadow() {
        isShadowPass = false;
        SHADOW_SECTIONS.clear();
    }

    public static void renderLayer(RenderType layer, Matrix4fc modelView, Matrix4fc projection, double camX, double camY,
            double camZ) {
        LevelRendererInvoker renderer = renderer();
        if (!isShadowPass) {
            draw(renderer, layer, modelView, projection, camX, camY, camZ);
            return;
        }
//#if MC >= 1.21.1
        ObjectArrayList<SectionRenderDispatcher.RenderSection> sections = renderer.chaoslumen$visibleSections();
//#else
        //$$ ObjectArrayList<Object> sections = renderer.chaoslumen$renderChunksInFrustum();
//#endif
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

//#if MC >= 1.21.1
    private static void collectShadowSections(ViewArea area, double camX, double camY, double camZ) {
        for (SectionRenderDispatcher.RenderSection section : area.sections) {
            boolean hasGeometry = !section.getCompiled().hasNoRenderableLayers();
            if (hasGeometry && isInShadowFrustum(section.getOrigin(), camX, camY, camZ)) {
                SHADOW_SECTIONS.add(section);
            }
        }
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
//#endif

    private static void drawWithoutConsumingTranslucentResort(LevelRendererInvoker renderer, RenderType layer,
            Matrix4fc modelView, Matrix4fc projection, double camX, double camY, double camZ) {
        double resortX = renderer.chaoslumen$xTransparentOld();
        double resortY = renderer.chaoslumen$yTransparentOld();
        double resortZ = renderer.chaoslumen$zTransparentOld();
        setLastTranslucentResortPosition(renderer, camX, camY, camZ);
        try {
            draw(renderer, layer, modelView, projection, camX, camY, camZ);
        } finally {
            setLastTranslucentResortPosition(renderer, resortX, resortY, resortZ);
        }
    }

    private static void setLastTranslucentResortPosition(LevelRendererInvoker renderer, double x, double y, double z) {
        renderer.chaoslumen$setXTransparentOld(x);
        renderer.chaoslumen$setYTransparentOld(y);
        renderer.chaoslumen$setZTransparentOld(z);
    }

    private static void draw(LevelRendererInvoker renderer, RenderType layer, Matrix4fc modelView,
            Matrix4fc projection, double camX, double camY, double camZ) {
//#if MC >= 1.21.1
        renderer.chaoslumen$renderSectionLayer(layer, camX, camY, camZ, MODEL_VIEW.set(modelView),
                PROJECTION.set(projection));
//#else
        //$$ POSE.last().pose().set(modelView);
        //$$ renderer.chaoslumen$renderChunkLayer(layer, POSE, camX, camY, camZ, PROJECTION.set(projection));
//#endif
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
        return LumenShadowCasterDistance.isCameraRelativeBoxWithin(maxShadowDistance, minX, minY, minZ, maxX, maxY,
                maxZ) && SHADOW_FRUSTUM.testAab(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static LevelRendererInvoker renderer() {
        return (LevelRendererInvoker) Minecraft.getInstance().levelRenderer;
    }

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
                //$$ if (isRenderChunkInfoConstructor(constructor)) {
                    //$$ return unreflectOrWarn(constructor);
                //$$ }
            //$$ }
        //$$ }
        //$$ ChaosLumen.LOGGER.warn("Vanilla shadow terrain falls back to the camera's sections: no RenderChunkInfo");
        //$$ return null;
    //$$ }
//$$
    //$$ private static boolean isRenderChunkInfoConstructor(Constructor<?> constructor) {
        //$$ Class<?>[] parameters = constructor.getParameterTypes();
        //$$ return parameters.length == 3 && parameters[0] == ChunkRenderDispatcher.RenderChunk.class
                //$$ && parameters[1] == Direction.class && parameters[2] == int.class;
    //$$ }
//$$
    //$$ private static MethodHandle unreflectOrWarn(Constructor<?> constructor) {
        //$$ try {
            //$$ constructor.setAccessible(true);
            //$$ return MethodHandles.lookup().unreflectConstructor(constructor);
        //$$ } catch (ReflectiveOperationException | RuntimeException e) {
            //$$ ChaosLumen.LOGGER.warn("Vanilla shadow terrain falls back to the camera's sections", e);
            //$$ return null;
        //$$ }
    //$$ }
//#endif
}
