//#file-if MC < 26.3
package dev.elifian.avel.common.compat.sodium;

import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.avel.common.glsl.layout.AvelDrawFlag;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.runtime.draw.AvelSceneBatch;
import dev.elifian.avel.common.runtime.draw.AvelTerrainKeys;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import java.util.Locale;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4fc;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#endif

public final class AvelSodiumProgramTakeover {
//#if MC >= 1.21.1
    private static final AvelVertexLayout TERRAIN_VERTEX_LAYOUT = AvelVertexLayouts.sodium08();
//#else
    //$$ private static final String EMBEDDIUM_MARKER_CLASS = "org.embeddedt.embeddium.api.EmbeddiumConstants";
    //$$ private static final boolean IS_EMBEDDIUM = AvelSodiumCompat.isClassPresent(EMBEDDIUM_MARKER_CLASS);
    //$$ private static final AvelVertexLayout TERRAIN_VERTEX_LAYOUT = IS_EMBEDDIUM ? AvelVertexLayouts.embeddium03() : AvelVertexLayouts.sodium05();
//#endif
    private static final int MISSING_UNIFORM = -1;
    private static final String[] CAMERA_PASS_LABELS = createPassLabels("avel sodium ");
    private static final String[] SHADOW_PASS_LABELS = createPassLabels("avel sodium shadow ");
    /** GL depth, cull and offset stay as Sodium set them. */
    private static final ChaosGpuRenderState LIVE_HOST_STATE = ChaosGpuRenderState.create();
    private static final AvelTerrainKeys KEYS = new AvelTerrainKeys(TERRAIN_VERTEX_LAYOUT);
    private static final AvelSceneBatch BATCH = new AvelSceneBatch();

    private static ChaosGpuRenderPass activeRenderPass;
    private static int regionOffsetUniform = MISSING_UNIFORM;
    private static Matrix4fc modelViewMatrix;
    private static Matrix4fc projectionMatrix;
    private static float texCoordShrinkU = AvelVertexLayouts.SODIUM_06_TEX_COORD_SHRINK;
    private static float texCoordShrinkV = AvelVertexLayouts.SODIUM_06_TEX_COORD_SHRINK;

    private AvelSodiumProgramTakeover() {
    }

    public static AvelVertexLayout terrainVertexLayout() {
        return TERRAIN_VERTEX_LAYOUT;
    }

    /** Binds the plan's terrain program over the Sodium program just bound; Sodium keeps the layer when the plan has none. */
    public static void bindPackProgram(TerrainRenderPass sodiumPass) {
        if (isPackProgramBound() || !AvelSodiumCompat.usesExtendedVertexFormat()) return;
        TerrainLayer layer = terrainLayerOf(sodiumPass);
        AvelRuntime runtime = AvelWorld.runtime();
        AvelSceneDraws sceneDraws = runtime.terrainDraws(layer);
        if (sceneDraws == null) return;
        ChaosGpuExecutor executor = ChaosGpu.executor();
        ChaosGpuRenderPass renderPass = executor.beginRenderPass(passLabel(runtime, layer));
        ChaosGpuPipeline pipeline = BATCH.begin(sceneDraws, renderPass, KEYS.key(layer), AvelBlendTracker.current(), LIVE_HOST_STATE, executor.minecraftTexture(TextureAtlas.LOCATION_BLOCKS), AvelDrawFlag.NO_FLAGS, null);
        if (pipeline == null) {
            renderPass.close();
            return;
        }
        uploadSodiumLayoutUniforms(pipeline, renderPass);
        activeRenderPass = renderPass;
    }

    public static void unbindPackProgram() {
        ChaosGpuRenderPass renderPass = activeRenderPass;
        if (renderPass == null) return;
        clearActiveProgramState();
        BATCH.end();
        renderPass.close();
    }

    public static boolean forwardProjectionMatrix(Matrix4fc matrix) {
        if (!isPackProgramBound()) return false;
        activeRenderPass.restorePipeline();
        projectionMatrix = matrix;
        uploadMatricesOnceBothAreKnown();
        return true;
    }

    public static boolean forwardModelViewMatrix(Matrix4fc matrix) {
        if (!isPackProgramBound()) return false;
        activeRenderPass.restorePipeline();
        modelViewMatrix = matrix;
        uploadMatricesOnceBothAreKnown();
        return true;
    }

    public static boolean forwardRegionOffset(float x, float y, float z) {
        if (!isPackProgramBound()) return false;
        if (isUniformPresent(regionOffsetUniform)) activeRenderPass.uniformFloat3(regionOffsetUniform, x, y, z);
        return true;
    }

    public static void captureTexCoordShrink(float u, float v) {
        texCoordShrinkU = u;
        texCoordShrinkV = v;
    }

    static void selectSectionTransform(AvelChunkTransform transform) {
        if (AvelChunkDrawTransform.selectSection(transform)) {
            activeRenderPass.restorePipeline();
            uploadMatricesOnceBothAreKnown();
        }
    }

    static boolean isPackProgramBound() {
        return activeRenderPass != null;
    }

    private static void uploadSodiumLayoutUniforms(ChaosGpuPipeline pipeline, ChaosGpuRenderPass renderPass) {
        int texCoordShrinkUniform = pipeline.uniform(AvelVertexLayouts.UNIFORM_SODIUM_TEX_COORD_SHRINK);
        if (isUniformPresent(texCoordShrinkUniform)) {
            renderPass.uniformFloat2(texCoordShrinkUniform, texCoordShrinkU, texCoordShrinkV);
        }
        regionOffsetUniform = pipeline.uniform(AvelVertexLayouts.UNIFORM_SODIUM_REGION_OFFSET);
    }

    private static void uploadMatricesOnceBothAreKnown() {
        if (modelViewMatrix != null && projectionMatrix != null) {
            BATCH.setMatrices(modelViewMatrix, projectionMatrix);
        }
    }

    private static void clearActiveProgramState() {
        activeRenderPass = null;
        modelViewMatrix = null;
        projectionMatrix = null;
        regionOffsetUniform = MISSING_UNIFORM;
    }

    private static boolean isUniformPresent(int uniformLocation) {
        return uniformLocation >= 0;
    }

    private static String passLabel(AvelRuntime runtime, TerrainLayer layer) {
        String[] labels = runtime.isRenderingShadow() ? SHADOW_PASS_LABELS : CAMERA_PASS_LABELS;
        return labels[layer.ordinal()];
    }

    private static TerrainLayer terrainLayerOf(TerrainRenderPass sodiumPass) {
        if (isTranslucentPass(sodiumPass)) return TerrainLayer.TRANSLUCENT;
        if (sodiumPass.supportsFragmentDiscard()) return TerrainLayer.CUTOUT_MIPPED;
        return TerrainLayer.SOLID;
    }

    private static boolean isTranslucentPass(TerrainRenderPass sodiumPass) {
//#if MC >= 1.21.1
        return sodiumPass.isTranslucent();
//#else
        //$$ return sodiumPass.isReverseOrder();
//#endif
    }

    private static String[] createPassLabels(String prefix) {
        TerrainLayer[] layers = TerrainLayer.values();
        String[] labels = new String[layers.length];
        for (TerrainLayer layer : layers) labels[layer.ordinal()] = prefix + layer.name().toLowerCase(Locale.ROOT);
        return labels;
    }
}
