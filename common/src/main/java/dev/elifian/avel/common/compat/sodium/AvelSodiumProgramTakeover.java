package dev.elifian.avel.common.compat.sodium;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#else
//$$ import me.jellysquid.mods.sodium.client.gl.shader.GlProgram;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
//#endif
import org.joml.Matrix4fc;

public final class AvelSodiumProgramTakeover {
//#if MC >= 1.21.1
    private static final AvelVertexLayout TERRAIN_VERTEX_LAYOUT = AvelVertexLayouts.sodium08();
//#else
    //$$ private static final String EMBEDDIUM_MARKER_CLASS = "org.embeddedt.embeddium.api.EmbeddiumConstants";
    //$$ private static final boolean IS_EMBEDDIUM = AvelSodiumCompat.isClassPresent(EMBEDDIUM_MARKER_CLASS);
    //$$ private static final AvelVertexLayout TERRAIN_VERTEX_LAYOUT =
            //$$ IS_EMBEDDIUM ? AvelVertexLayouts.embeddium03() : AvelVertexLayouts.sodium05();
//#endif
    private static final String VERTEX_LAYOUT = TERRAIN_VERTEX_LAYOUT.name();
    private static final int MISSING_UNIFORM = -1;
    private static final String[] CAMERA_PASS_LABELS = createPassLabels("avel sodium ");
    private static final String[] SHADOW_PASS_LABELS = createPassLabels("avel sodium shadow ");
    private static final Set<AvelTerrainProgram> PROGRAMS_THAT_FAILED_TO_BIND =
            Collections.newSetFromMap(new WeakHashMap<>());

    private static ChaosGpuRenderPass activeRenderPass;
    private static AvelTerrainProgram activeProgram;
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

    public static void bindPackProgram(TerrainRenderPass sodiumPass, GlProgram<ChunkShaderInterface> sodiumProgram) {
        TerrainLayer layer = terrainLayerOf(sodiumPass);
        AvelRuntime runtime = AvelWorld.runtime();
        AvelTerrainProgram program = findUsablePackProgram(runtime, layer);
        if (program == null) {
            return;
        }
        ChaosGpuRenderPass renderPass = ChaosGpu.executor().beginRenderPass(passLabel(runtime, layer));
        if (!tryBindProgram(program, renderPass, layer)) {
            restoreSodiumProgram(sodiumProgram);
            return;
        }
        activeRenderPass = renderPass;
        activeProgram = program;
    }

    public static void unbindPackProgram() {
        ChaosGpuRenderPass renderPass = activeRenderPass;
        if (renderPass == null) {
            return;
        }
        AvelTerrainProgram program = activeProgram;
        clearActiveProgramState();
        try {
            program.unbind();
        } finally {
            renderPass.close();
        }
    }

    public static boolean forwardProjectionMatrix(Matrix4fc matrix) {
        if (!isPackProgramBound()) {
            return false;
        }
        activeRenderPass.restorePipeline();
        projectionMatrix = matrix;
        uploadMatricesOnceBothAreKnown();
        return true;
    }

    public static boolean forwardModelViewMatrix(Matrix4fc matrix) {
        if (!isPackProgramBound()) {
            return false;
        }
        activeRenderPass.restorePipeline();
        modelViewMatrix = matrix;
        uploadMatricesOnceBothAreKnown();
        return true;
    }

    public static boolean forwardRegionOffset(float x, float y, float z) {
        if (!isPackProgramBound()) {
            return false;
        }
        activeRenderPass.restorePipeline();
        if (isUniformPresent(regionOffsetUniform)) {
            activeRenderPass.uniformFloat3(regionOffsetUniform, x, y, z);
        }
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

    private static AvelTerrainProgram findUsablePackProgram(AvelRuntime runtime, TerrainLayer layer) {
        if (isPackProgramBound() || !runtime.isActive() || !AvelSodiumCompat.usesExtendedVertexFormat()) {
            return null;
        }
        AvelTerrainProgram program = runtime.terrainProgram(layer);
        if (program == null || PROGRAMS_THAT_FAILED_TO_BIND.contains(program)) {
            return null;
        }
        return program;
    }

    private static boolean tryBindProgram(AvelTerrainProgram program, ChaosGpuRenderPass renderPass,
            TerrainLayer layer) {
        try {
            program.bind(renderPass, VERTEX_LAYOUT);
            uploadSodiumLayoutUniforms(program.pipeline(VERTEX_LAYOUT), renderPass);
            return true;
        } catch (RuntimeException exception) {
            renderPass.close();
            PROGRAMS_THAT_FAILED_TO_BIND.add(program);
            Avel.LOGGER.error("Pack terrain program for Sodium layer {} failed to bind; Sodium keeps drawing it",
                    layer, exception);
            return false;
        }
    }

    private static void uploadSodiumLayoutUniforms(ChaosGpuPipeline pipeline, ChaosGpuRenderPass renderPass) {
        int texCoordShrinkUniform = pipeline.uniform(AvelVertexLayouts.UNIFORM_SODIUM_TEX_COORD_SHRINK);
        if (isUniformPresent(texCoordShrinkUniform)) {
            renderPass.uniformFloat2(texCoordShrinkUniform, texCoordShrinkU, texCoordShrinkV);
        }
        regionOffsetUniform = pipeline.uniform(AvelVertexLayouts.UNIFORM_SODIUM_REGION_OFFSET);
    }

    private static void restoreSodiumProgram(GlProgram<ChunkShaderInterface> sodiumProgram) {
        sodiumProgram.bind();
        sodiumProgram.getInterface().setupState();
    }

    private static void uploadMatricesOnceBothAreKnown() {
        if (modelViewMatrix != null && projectionMatrix != null) {
            activeProgram.setMatrices(modelViewMatrix, projectionMatrix);
        }
    }

    private static void clearActiveProgramState() {
        activeRenderPass = null;
        activeProgram = null;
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
        if (isTranslucentPass(sodiumPass)) {
            return TerrainLayer.TRANSLUCENT;
        }
        if (sodiumPass.supportsFragmentDiscard()) {
            return TerrainLayer.CUTOUT_MIPPED;
        }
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
        for (TerrainLayer layer : layers) {
            labels[layer.ordinal()] = prefix + layer.name().toLowerCase(Locale.ROOT);
        }
        return labels;
    }
}
