//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.world.AvelRuntime;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;

/**
 * Routes each Flywheel instancing draw through the pack program between {@code MaterialRenderState.setup} and the draw call.
 * Draws the pack cannot take yet keep Flywheel's program; the bindings the pack bind replaced are put back before them.
 */
public final class AvelFlywheelDraws {
    private static final String PASS_LABEL = "flywheel";
    private static final int SHADER_TEXTURE_SLOTS = 12;
    private static final Map<Integer, Optional<AvelFlywheelProgram>> PROGRAMS = new HashMap<>();
    private static final int[] HOST_BLOCK_BUFFERS = new int[AvelFlywheelProgram.FLYWHEEL_BLOCK_BINDINGS];
    private static final long[] HOST_BLOCK_OFFSETS = new long[AvelFlywheelProgram.FLYWHEEL_BLOCK_BINDINGS];
    private static final long[] HOST_BLOCK_SIZES = new long[AvelFlywheelProgram.FLYWHEEL_BLOCK_BINDINGS];

    private static ChaosGpuRenderPass boundPass;
    private static ChaosGpuPipeline boundPipeline;
    private static AvelFlywheelProgram boundProgram;
    private static int boundFlywheelProgram;
    private static Material boundMaterial;
    private static boolean hasHostBlocks;
    private static int replacedTextureUnits;
    private static boolean areHostBindingsReplaced;
    private static Matrix4f casterModelView;
    private static float casterCullRange;

    private AvelFlywheelDraws() {
    }

    public static boolean beforeSetup(Material material) {
        if (boundPass != null && GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == boundFlywheelProgram && hasSameState(boundMaterial, material)) {
            GlStateManager._glUseProgram(ChaosGlInterop.id(boundPipeline));
            boundProgram.mirrorInto(boundPipeline, casterCullRange);
            return true;
        }
        release();
        return false;
    }

    public static void afterSetup(Material material) {
        if (!AvelWorld.isInstalled()) return;
        int flywheelProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        if (takeOver(material, flywheelProgram)) return;
        GlStateManager._glUseProgram(flywheelProgram);
        restoreHostBindings();
        if (casterModelView != null) hideDraw();
    }

    public static void beforeOitSetup() {
        release();
        restoreHostBindings();
    }

    public static void beforeReset() {
        release();
        restoreHostBindings();
        hasHostBlocks = false;
    }

    static void drawShadowCasters(AvelFlywheelShadowSource source, Matrix4f modelView, float cullRange) {
        casterModelView = modelView;
        casterCullRange = cullRange;
        try {
            source.avel$drawShadowCasters();
        } finally {
            casterModelView = null;
            casterCullRange = 0.0f;
        }
    }

    private static boolean takeOver(Material material, int flywheelProgram) {
        AvelFlywheelProgram program = program(flywheelProgram);
        ShaderInstance shader = shaderFor(material);
        if (program == null || shader == null) return false;
        if (!hasHostBlocks) captureHostBlocks();
        Matrix4f modelView = casterModelView != null ? casterModelView : RenderSystem.getModelViewMatrix();
        shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, modelView, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        AvelRuntime runtime = AvelWorld.runtime();
        ChaosGpuRenderPass pass = ChaosGpu.executor().beginRenderPass(PASS_LABEL);
        pass.retainRenderTarget();
        areHostBindingsReplaced = true;
        replacedTextureUnits = program.hostTextureUnits();
        runtime.forceDrawFamily(isTranslucent(material) ? AvelProgramFamily.BLOCK_TRANSLUCENT : AvelProgramFamily.BLOCK);
        ChaosGpuPipeline pipeline;
        try {
            pipeline = runtime.bindForeignGeometry(pass, shader, program.layout());
        } finally {
            runtime.forceDrawFamily(null);
        }
        if (pipeline == null) {
            pass.close();
            return false;
        }
        boundPass = pass;
        if (ChaosGlInterop.drawMode(GL11.GL_TRIANGLES) != GL11.GL_TRIANGLES) {
            release();
            return false;
        }
        program.mirrorInto(pipeline, casterCullRange);
        for (AvelFlywheelProgram.Block block : program.blocks()) bindHostBlock(AvelFlywheelProgram.MIRRORED_BLOCK_BASE + block.binding(), block.binding());
        boundPipeline = pipeline;
        boundProgram = program;
        boundFlywheelProgram = flywheelProgram;
        boundMaterial = material;
        return true;
    }

    /** Flywheel deletes and recompiles its programs when a new material shader appears, so GL program ids get reused. */
    public static void forgetPrograms() {
        PROGRAMS.clear();
    }

    private static AvelFlywheelProgram program(int glProgram) {
        return PROGRAMS.computeIfAbsent(glProgram, analyzed -> Optional.ofNullable(AvelFlywheelProgram.analyze(analyzed))).orElse(null);
    }

    private static ShaderInstance shaderFor(Material material) {
        if (isTranslucent(material)) return GameRenderer.getRendertypeEntityTranslucentShader();
        return material.cutout() == CutoutShaders.OFF ? GameRenderer.getRendertypeEntitySolidShader() : GameRenderer.getRendertypeEntityCutoutNoCullShader();
    }

    private static boolean isTranslucent(Material material) {
        return material.transparency() != Transparency.OPAQUE;
    }

    private static boolean hasSameState(Material bound, Material next) {
        return bound == next || (bound.blur() == next.blur() && bound.mipmap() == next.mipmap() && bound.backfaceCulling() == next.backfaceCulling() && bound.polygonOffset() == next.polygonOffset() && bound.depthTest() == next.depthTest() && bound.transparency() == next.transparency() && bound.writeMask() == next.writeMask() && bound.cutout() == next.cutout() && bound.texture().equals(next.texture()));
    }

    private static void release() {
        ChaosGpuRenderPass pass = boundPass;
        if (pass == null) return;
        boundPass = null;
        boundPipeline = null;
        boundProgram = null;
        boundMaterial = null;
        try {
            pass.close();
        } finally {
            AvelWorld.runtime().releaseChaosGeometry();
        }
    }

    private static void captureHostBlocks() {
        for (int binding = 0; binding < HOST_BLOCK_BUFFERS.length; binding++) {
            HOST_BLOCK_BUFFERS[binding] = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, binding);
            HOST_BLOCK_OFFSETS[binding] = GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_START, binding);
            HOST_BLOCK_SIZES[binding] = GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE, binding);
        }
        hasHostBlocks = true;
        ChaosGpu.executor().forgetHostBindings();
    }

    private static void restoreHostBindings() {
        if (!areHostBindingsReplaced) return;
        areHostBindingsReplaced = false;
        for (int binding = 0; binding < HOST_BLOCK_BUFFERS.length; binding++) bindHostBlock(binding, binding);
        int activeTexture = GlStateManager._getActiveTexture();
        for (int unit = 0; unit < SHADER_TEXTURE_SLOTS; unit++) {
            if ((replacedTextureUnits >>> unit & 1) == 0) continue;
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(RenderSystem.getShaderTexture(unit));
        }
        GlStateManager._activeTexture(activeTexture);
        ChaosGpu.executor().forgetHostBindings();
    }

    private static void bindHostBlock(int target, int binding) {
        long size = HOST_BLOCK_SIZES[binding];
        if (size == 0) GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, target, HOST_BLOCK_BUFFERS[binding]);
        else GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, target, HOST_BLOCK_BUFFERS[binding], HOST_BLOCK_OFFSETS[binding], size);
    }

    private static void hideDraw() {
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(false);
    }
}
