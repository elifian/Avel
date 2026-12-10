//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.runtime.host.AvelRuntime;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.gl.Driver;
import dev.engine_room.flywheel.backend.gl.GlCompat;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL40;
import org.lwjgl.opengl.GL43;

/**
 * Routes each Flywheel draw through the pack program between {@code MaterialRenderState.setup} and the draw call.
 * Draws the pack cannot take yet keep Flywheel's program; the bindings the pack bind replaced are put back before them.
 */
public final class AvelFlywheelDraws {
    private static final String PASS_LABEL = "flywheel";
    private static final int SHADER_TEXTURE_SLOTS = 12;
    private static final Map<Integer, Optional<AvelFlywheelProgram>> PROGRAMS = new HashMap<>();
    private static final int[] HOST_BLOCK_BUFFERS = new int[AvelFlywheelProgram.FLYWHEEL_BLOCK_BINDINGS];
    private static final long[] HOST_BLOCK_OFFSETS = new long[AvelFlywheelProgram.FLYWHEEL_BLOCK_BINDINGS];
    private static final long[] HOST_BLOCK_SIZES = new long[AvelFlywheelProgram.FLYWHEEL_BLOCK_BINDINGS];
    private static final int[] HOST_STORAGE_BUFFERS = new int[AvelFlywheelProgram.FLYWHEEL_STORAGE_BINDINGS];
    private static final long[] HOST_STORAGE_OFFSETS = new long[AvelFlywheelProgram.FLYWHEEL_STORAGE_BINDINGS];
    private static final long[] HOST_STORAGE_SIZES = new long[AvelFlywheelProgram.FLYWHEEL_STORAGE_BINDINGS];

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
    private static int flywheelProgram;

    private AvelFlywheelDraws() {
    }

    public static boolean beforeSetup(Material material) {
        if (boundPass != null && flywheelProgram == boundFlywheelProgram && hasSameState(boundMaterial, material)) {
            GlStateManager._glUseProgram(ChaosGlInterop.id(boundPipeline));
            boundProgram.mirrorInto(boundPipeline, casterCullRange);
            return true;
        }
        release();
        return false;
    }

    public static void afterSetup(Material material) {
        if (!AvelWorld.isInstalled()) return;
        if (takeOver(material, flywheelProgram)) return;
        GlStateManager._glUseProgram(flywheelProgram);
        restoreHostBindings();
        if (casterModelView != null) hideDraw();
    }

    /**
     * Flywheel's OIT framebuffer composites into the vanilla main target, which the pack never shows, so while a pack is installed
     * order-independent draws run once with plain translucent blending through the pack program instead.
     */
    public static boolean drawsOitThroughPack() {
        return AvelWorld.isInstalled();
    }

    /** Returns true when the draw was set up for the pack and Flywheel's OIT setup must be skipped. */
    public static boolean beforeOitSetup(Material material) {
        if (drawsOitThroughPack()) {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            MaterialRenderState.setup(material);
            return true;
        }
        release();
        restoreHostBindings();
        return false;
    }

    /** The next culling group binds its own storage buffers, which the bound pack draw would otherwise restore over. */
    public static void beforeGroupDraw() {
        release();
    }

    public static void beforeReset() {
        release();
        restoreHostBindings();
        hasHostBlocks = false;
    }

    public static void onProgramBind(int glProgram) {
        flywheelProgram = glProgram;
    }

    public static boolean drawIndirect(int mode, int type, int start, int end, long stride) {
        if (boundPass == null) return false;
        long offset = start * stride;
        if (GlCompat.DRIVER != Driver.INTEL) {
            boundProgram.setBaseDraw(boundPipeline, start);
            GL43.glMultiDrawElementsIndirect(mode, type, offset, end - start, (int) stride);
            return true;
        }
        for (int draw = start; draw < end; draw++) {
            boundProgram.setBaseDraw(boundPipeline, draw);
            GL40.glDrawElementsIndirect(mode, type, offset);
            offset += stride;
        }
        return true;
    }

    static void drawShadowCasters(AvelFlywheelShadowSource source, Matrix4f modelView, Matrix4fc cullViewProjection, float cullRange) {
        casterModelView = modelView;
        casterCullRange = cullRange;
        try {
            source.avel$drawShadowCasters(cullViewProjection);
        } finally {
            casterModelView = null;
            casterCullRange = 0.0f;
        }
    }

    private static boolean takeOver(Material material, int flywheelProgram) {
        // Order-independent materials reach this only from beforeOitSetup under a pack. Other translucent materials keep
        // Flywheel's program: treating them as ordinary BLOCK_TRANSLUCENT geometry corrupts partially transparent Create visuals.
        if (isTranslucent(material) && material.transparency() != Transparency.ORDER_INDEPENDENT) return false;
        AvelFlywheelProgram program = program(flywheelProgram);
        ShaderInstance shader = shaderFor(material);
        if (program == null || shader == null) return false;
        if (!hasHostBlocks) captureHostBlocks();
        captureStorage(program);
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
        boundProgram = program;
        if (ChaosGlInterop.drawMode(GL11.GL_TRIANGLES) != GL11.GL_TRIANGLES) {
            release();
            return false;
        }
        int storageBase = AvelFlywheelProgram.mirroredStorageBase();
        for (AvelFlywheelProgram.Block block : program.storageBlocks()) {
            bindHostStorage(storageBase + block.binding(), block.binding());
        }
        if (!program.storageBlocks().isEmpty()) AvelFlywheelPreviousMatrices.bindIndirect(AvelFlywheelProgram.previousMatricesBinding());
        if (!program.storageBlocks().isEmpty()) AvelFlywheelPreviousInstances.bindIndirect(AvelFlywheelProgram.previousInstancesBinding(), HOST_STORAGE_BUFFERS[AvelFlywheelPreviousInstances.INSTANCE_BINDING]);
        program.mirrorInto(pipeline, casterCullRange);
        for (AvelFlywheelProgram.Block block : program.blocks()) {
            bindHostBlock(AvelFlywheelProgram.MIRRORED_BLOCK_BASE + block.binding(), block.binding());
        }
        boundPipeline = pipeline;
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

    /** The pack pipeline may bind its own storage buffers over Flywheel's, which later Flywheel draws and dispatches still read. */
    private static void release() {
        ChaosGpuRenderPass pass = boundPass;
        if (pass == null) return;
        AvelFlywheelProgram program = boundProgram;
        boundPass = null;
        boundPipeline = null;
        boundProgram = null;
        boundMaterial = null;
        try {
            pass.close();
        } finally {
            AvelWorld.runtime().releaseChaosGeometry();
            restoreStorage(program);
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

    private static void captureStorage(AvelFlywheelProgram program) {
        for (AvelFlywheelProgram.Block block : program.storageBlocks()) {
            int binding = block.binding();
            HOST_STORAGE_BUFFERS[binding] = GL30.glGetIntegeri(GL43.GL_SHADER_STORAGE_BUFFER_BINDING, binding);
            HOST_STORAGE_OFFSETS[binding] = GL32.glGetInteger64i(GL43.GL_SHADER_STORAGE_BUFFER_START, binding);
            HOST_STORAGE_SIZES[binding] = GL32.glGetInteger64i(GL43.GL_SHADER_STORAGE_BUFFER_SIZE, binding);
        }
    }

    private static void restoreStorage(AvelFlywheelProgram program) {
        for (AvelFlywheelProgram.Block block : program.storageBlocks()) {
            bindHostStorage(block.binding(), block.binding());
        }
        ChaosGpu.executor().forgetHostBindings();
    }

    private static void bindHostStorage(int target, int binding) {
        long size = HOST_STORAGE_SIZES[binding];
        if (size == 0) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, target, HOST_STORAGE_BUFFERS[binding]);
        else GL30.glBindBufferRange(GL43.GL_SHADER_STORAGE_BUFFER, target, HOST_STORAGE_BUFFERS[binding], HOST_STORAGE_OFFSETS[binding], size);
    }

    private static void hideDraw() {
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(false);
    }
}
