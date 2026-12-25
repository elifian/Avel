//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuDepthTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuLayout;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.hiz.ChaosGpuHiZ;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

public final class AvelTerrainOcclusion {
    private static final String SHADER = "runtime/terrain_occlusion.csh";
    private static final String LABEL = "avel terrain occlusion";
    private static final String OCCLUSION_FUNCTIONS = "AVEL_HIZ_OCCLUSION";
    private static final int COMMAND_BYTES = 20;
    private static final int SECTION_BYTES = 4 * Integer.BYTES;
    private static final int WORKGROUP_SIZE = 64;
    private static final int SECTIONS_BINDING = 0;
    private static final int FIRST_COMMANDS_BINDING = 1;
    private static final int SECOND_COMMANDS_BINDING = 2;
    private static final int CULL_BARRIERS = ChaosGpuBarrier.SHADER_STORAGE | ChaosGpuBarrier.COMMAND;
    private static final int IDLE = 0;
    private static final int FIRST_PHASE = 1;
    private static final int SECOND_PHASE = 2;

    private static final ChaosGpuBindings BINDINGS = new ChaosGpuBindings();
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static ByteBuffer commands = ByteBuffer.allocateDirect(0);
    private static ByteBuffer sections = ByteBuffer.allocateDirect(0);
    private static int opaqueDraws;
    private static int armedDraws;
    private static int commandCount;
    private static int sectionCount;
    private static boolean awaitsSections;
    private static GpuBuffer batchBuffer;
    private static long batchOffset;
    private static int phase = IDLE;
    private static boolean awaitsCulling;
    private static boolean redirected;
    private static boolean hasHistory;
    private static int cameraBlockX;
    private static int cameraBlockY;
    private static int cameraBlockZ;
    private static float cameraFractionX;
    private static float cameraFractionY;
    private static float cameraFractionZ;
    private static @Nullable AvelPipelineBuild build;
    private static ChaosGpuPipeline pipeline;
    private static ChaosGpuHiZ hiZ;
    private static ChaosGpuBuffer sectionBuffer;
    private static ChaosGpuBuffer firstCommands;
    private static ChaosGpuBuffer secondCommands;

    private AvelTerrainOcclusion() {
    }

    public static void countOpaqueDraws(int count) {
        opaqueDraws += count;
    }

    public static void beginBatch(boolean isMainView) {
        armedDraws = isMainView ? opaqueDraws : 0;
        opaqueDraws = 0;
        if (isMainView) {
            commandCount = 0;
            sectionCount = 0;
            batchBuffer = null;
        }
    }

    public static void captureCommands(GpuBuffer buffer, long offset) {
        if (armedDraws == 0) return;
        int bytes = armedDraws * COMMAND_BYTES;
        if (commands.capacity() < bytes) commands = ByteBuffer.allocateDirect(Math.max(bytes, 2 * commands.capacity()));
        AvelIndirectCommands.copyPrefixTo(commands, bytes);
        commandCount = armedDraws;
        armedDraws = 0;
        batchBuffer = buffer;
        batchOffset = offset;
        awaitsSections = true;
    }

    public static void captureSections(List<DynamicGpuData.ChunkSectionInfo> infos) {
        if (!awaitsSections) return;
        awaitsSections = false;
        int bytes = infos.size() * SECTION_BYTES;
        if (sections.capacity() < bytes) sections = ByteBuffer.allocateDirect(Math.max(bytes, 2 * sections.capacity()));
        long cursor = MemoryUtil.memAddress(sections);
        for (DynamicGpuData.ChunkSectionInfo info : infos) {
            MemoryUtil.memPutInt(cursor, info.x());
            MemoryUtil.memPutInt(cursor + Integer.BYTES, info.y());
            MemoryUtil.memPutInt(cursor + 2 * Integer.BYTES, info.z());
            cursor += SECTION_BYTES;
        }
        sectionCount = infos.size();
    }

    public static void beginOpaque() {
        if (commandCount > 0 && sectionCount > 0 && isPipelineReady()) {
            phase = FIRST_PHASE;
            awaitsCulling = true;
            redirected = false;
        }
    }

    public static boolean finishOpaque() {
        if (phase == FIRST_PHASE && redirected) {
            phase = SECOND_PHASE;
            awaitsCulling = true;
            return true;
        }
        phase = IDLE;
        return false;
    }

    public static void endOpaque() {
        phase = IDLE;
    }

    public static boolean redirects(GpuBufferSlice slice) {
        return phase != IDLE && slice.buffer() == batchBuffer && slice.offset() >= batchOffset && slice.offset() + slice.length() <= batchOffset + (long) commandCount * COMMAND_BYTES;
    }

    public static long offset(GpuBufferSlice slice) {
        return slice.offset() - batchOffset;
    }

    public static ChaosGpuBuffer commands(ChaosGpuExecutor executor, ChaosGpuTexture depth, Matrix4fc projection, Matrix4fc modelView, Vec3 camera) {
        if (awaitsCulling) {
            awaitsCulling = false;
            if (phase == FIRST_PHASE) {
                cullAgainstPreviousFrame(executor, depth);
                captureView(projection, modelView, camera);
            } else {
                cullAgainstCurrentFrame(executor, depth);
            }
        }
        redirected = true;
        return phase == FIRST_PHASE ? firstCommands : secondCommands;
    }

    private static void cullAgainstPreviousFrame(ChaosGpuExecutor executor, ChaosGpuTexture depth) {
        ensureResources(executor);
        executor.writeBuffer(sectionBuffer, 0L, sections.clear().limit(sectionCount * SECTION_BYTES));
        executor.writeBuffer(firstCommands, 0L, commands.clear().limit(commandCount * COMMAND_BYTES));
        try (ChaosGpuComputePass pass = executor.beginComputePass(LABEL)) {
            pass.setPipeline(pipeline);
            boolean occludes = hasHistory && hiZ != null && hiZ.texture() != null;
            pass.bind(BINDINGS.clear().texture2D(ChaosGpuLayout.UNIT_ENGINE_HIZ, occludes ? hiZ.texture() : depth));
            dispatch(pass, false, occludes);
        }
    }

    private static void cullAgainstCurrentFrame(ChaosGpuExecutor executor, ChaosGpuTexture depth) {
        if (hiZ == null) hiZ = new ChaosGpuHiZ();
        try (ChaosGpuComputePass pass = executor.beginComputePass(LABEL)) {
            hasHistory = hiZ.build(pass, new ChaosGpuDepthTarget(depth, depth.width(), depth.height(), false, false));
            pass.setPipeline(pipeline);
            dispatch(pass, true, hasHistory);
        }
    }

    private static void dispatch(ChaosGpuComputePass pass, boolean isSecondPhase, boolean occludes) {
        pass.bind(BINDINGS.clear().storage(SECTIONS_BINDING, sectionBuffer).storage(FIRST_COMMANDS_BINDING, firstCommands).storage(SECOND_COMMANDS_BINDING, secondCommands));
        pass.uniformInt(pipeline.uniform("avel_commandCount"), commandCount);
        pass.uniformInt(pipeline.uniform("avel_secondPhase"), isSecondPhase ? 1 : 0);
        pass.uniformInt3(pipeline.uniform("avel_cameraBlock"), cameraBlockX, cameraBlockY, cameraBlockZ);
        pass.uniformFloat3(pipeline.uniform("avel_cameraFraction"), cameraFractionX, cameraFractionY, cameraFractionZ);
        pass.uniformInt(pipeline.uniform("HiZEnabled"), occludes ? 1 : 0);
        pass.uniformInt(pipeline.uniform("HiZSampler"), ChaosGpuLayout.UNIT_ENGINE_HIZ);
        if (occludes) {
            pass.uniformInt(pipeline.uniform("HiZLevels"), hiZ.levels());
            pass.uniformFloat2(pipeline.uniform("HiZScale"), hiZ.scaleX(), hiZ.scaleY());
            pass.uniformMatrix4(pipeline.uniform("HiZViewProj"), VIEW_PROJECTION);
        }
        pass.dispatch((commandCount + WORKGROUP_SIZE - 1) / WORKGROUP_SIZE, 1, 1);
        pass.barrier(CULL_BARRIERS);
    }

    private static void captureView(Matrix4fc projection, Matrix4fc modelView, Vec3 camera) {
        VIEW_PROJECTION.set(projection).mul(modelView);
        cameraBlockX = (int) Math.floor(camera.x);
        cameraBlockY = (int) Math.floor(camera.y);
        cameraBlockZ = (int) Math.floor(camera.z);
        cameraFractionX = (float) (camera.x - cameraBlockX);
        cameraFractionY = (float) (camera.y - cameraBlockY);
        cameraFractionZ = (float) (camera.z - cameraBlockZ);
    }

    /** Starts the culling shader on first ask; terrain draws unculled until it has linked. */
    private static boolean isPipelineReady() {
        if (pipeline != null) return true;
        if (build == null) {
            String source = AvelShaderResources.load(SHADER).replace(OCCLUSION_FUNCTIONS, ChaosGpuHiZ.occlusionSource());
            build = new AvelPipelineBuild(ChaosGpu.executor(), ChaosGpuPipelineDescriptor.compute(LABEL, ChaosGpuShaderSource.raw(LABEL, source)));
        }
        if (!build.isReady()) return false;
        pipeline = build.finish()[0];
        build = null;
        return true;
    }

    private static void ensureResources(ChaosGpuExecutor executor) {
        sectionBuffer = ensureCapacity(executor, sectionBuffer, "avel terrain sections", (long) sectionCount * SECTION_BYTES);
        firstCommands = ensureCapacity(executor, firstCommands, "avel terrain first commands", (long) commandCount * COMMAND_BYTES);
        secondCommands = ensureCapacity(executor, secondCommands, "avel terrain second commands", (long) commandCount * COMMAND_BYTES);
    }

    private static ChaosGpuBuffer ensureCapacity(ChaosGpuExecutor executor, ChaosGpuBuffer buffer, String label, long bytes) {
        if (buffer != null && buffer.size() >= bytes) return buffer;
        if (buffer != null) buffer.close();
        return executor.createBuffer(label, Math.max(bytes, buffer == null ? bytes : 2L * buffer.size()), ChaosGpuBufferUsage.DYNAMIC);
    }
}
