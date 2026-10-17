package dev.elifian.avel.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBufferUsage;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.avel.common.runtime.uniform.AvelExpression;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.avel.common.runtime.uniform.world.AvelBiomeScope;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

public final class AvelUniformBlocks {
    private static final String FRAME_BUFFER_LABEL = "avel frame";
    private static final String CUSTOM_BUFFER_LABEL = "avel custom";
    private static final int FRAME_TIME_OFFSET = AvelFrameLayout.offset("frameTime");

    private final ChaosGpuExecutor executor;
    private final AvelFrameWriter frame;
    private final ByteBuffer frameUploadView;
    private final ChaosGpuBuffer frameBuffer;
    private final AvelCustomUniforms customUniforms;
    private final ByteBuffer customBlock;
    private final ChaosGpuBuffer customBuffer;
    private final ByteBuffer uploadedCustomBlock;
    private boolean hasUploadedCustomBlock;
    private final AvelBiomeScope biomes = new AvelBiomeScope();
    private final AvelExpression.Scope expressionScope = this::readExpressionInput;
    private final Map<String, float[]> frameInputsByName = new HashMap<>();
    private final Map<String, BlockCopies> copiesByOwner = new HashMap<>();

    public AvelUniformBlocks(ChaosGpuExecutor executor, AvelCustomUniforms customUniforms) {
        this.executor = executor;
        this.customUniforms = customUniforms;
        this.frame = new AvelFrameWriter();
        this.frameUploadView = this.frame.buffer().duplicate();
        int customBlockSize = customUniforms.blockSize();
        ChaosGpuBuffer createdFrameBuffer = null;
        ByteBuffer createdCustomBlock = null;
        ChaosGpuBuffer createdCustomBuffer = null;
        try {
            createdFrameBuffer = executor.createBuffer(FRAME_BUFFER_LABEL, AvelFrameLayout.SIZE,
                    ChaosGpuBufferUsage.DYNAMIC);
            if (customBlockSize > 0) {
                createdCustomBlock = MemoryUtil.memCalloc(customBlockSize);
                createdCustomBuffer = executor.createBuffer(CUSTOM_BUFFER_LABEL, customBlockSize,
                        ChaosGpuBufferUsage.DYNAMIC);
            }
        } catch (RuntimeException exception) {
            releasePartialCreation(createdFrameBuffer, createdCustomBlock);
            throw exception;
        }
        this.frameBuffer = createdFrameBuffer;
        this.customBlock = createdCustomBlock;
        this.customBuffer = createdCustomBuffer;
        this.uploadedCustomBlock = createdCustomBlock == null ? null : ByteBuffer.allocateDirect(customBlockSize);
    }

    public AvelFrameWriter frame() {
        return this.frame;
    }

    public void writeBiomeUniforms(ClientLevel level, Vec3 eye) {
        this.biomes.update(level, eye.x, eye.y, eye.z);
        this.biomes.write(this.frame);
    }

    public void evaluateCustomUniforms() {
        if (this.customBlock != null) {
            this.customUniforms.evaluateExpressions(this.customBlock, this.expressionScope, frameTimeSeconds());
        }
    }

    public void updateProviderUniforms(float partialTick, AvelProfiler profiler) {
        if (this.customBlock != null) {
            this.customUniforms.updateProviders(this.customBlock, partialTick, profiler);
        }
    }

    public void uploadCustomUniforms() {
        if (this.customBlock == null) {
            return;
        }
        this.customBlock.clear();
        this.uploadedCustomBlock.clear();
        if (this.hasUploadedCustomBlock && this.customBlock.mismatch(this.uploadedCustomBlock) < 0) {
            return;
        }
        this.executor.writeBuffer(this.customBuffer, 0, this.customBlock);
        this.customBlock.clear();
        this.uploadedCustomBlock.put(this.customBlock);
        this.customBlock.clear();
        this.hasUploadedCustomBlock = true;
    }

    public void uploadFrameChanges() {
        if (!this.frame.hasChanges()) {
            return;
        }
        int start = this.frame.dirtyStart();
        this.frameUploadView.clear();
        this.frameUploadView.position(start).limit(this.frame.dirtyEnd());
        this.executor.writeBuffer(this.frameBuffer, start, this.frameUploadView);
        this.frame.markUploaded();
    }

    void bindTo(ChaosGpuPass pass, boolean usesCustomBlock) {
        uploadFrameChanges();
        pass.uniformBlock(AvelFrameLayout.BLOCK_NAME, AvelFrameLayout.BINDING, this.frameBuffer);
        if (usesCustomBlock && this.customBuffer != null) {
            pass.uniformBlock(AvelGlslTransformer.CUSTOM_BLOCK_NAME, AvelGlslTransformer.CUSTOM_BLOCK_BINDING,
                    this.customBuffer);
        }
    }

    void bindCopiesTo(ChaosGpuPass pass, String owner, boolean usesCustomBlock) {
        uploadFrameChanges();
        BlockCopies copies = this.copiesByOwner.computeIfAbsent(owner, this::createCopies);
        this.executor.copyBuffer(this.frameBuffer, copies.frame(), 0L, 0L, AvelFrameLayout.SIZE);
        pass.uniformBlock(AvelFrameLayout.BLOCK_NAME, AvelFrameLayout.BINDING, copies.frame());
        if (usesCustomBlock && copies.custom() != null) {
            this.executor.copyBuffer(this.customBuffer, copies.custom(), 0L, 0L, this.customBuffer.size());
            pass.uniformBlock(AvelGlslTransformer.CUSTOM_BLOCK_NAME, AvelGlslTransformer.CUSTOM_BLOCK_BINDING,
                    copies.custom());
        }
    }

    private BlockCopies createCopies(String owner) {
        ChaosGpuBuffer frame = this.executor.createBuffer(FRAME_BUFFER_LABEL + " for " + owner, AvelFrameLayout.SIZE,
                ChaosGpuBufferUsage.DYNAMIC);
        ChaosGpuBuffer custom = this.customBuffer == null ? null : this.executor.createBuffer(
                CUSTOM_BUFFER_LABEL + " for " + owner, this.customBuffer.size(), ChaosGpuBufferUsage.DYNAMIC);
        return new BlockCopies(frame, custom);
    }

    public void close() {
        this.copiesByOwner.values().forEach(BlockCopies::close);
        this.frameBuffer.close();
        if (this.customBuffer != null) {
            this.customBuffer.close();
        }
        if (this.customBlock != null) {
            MemoryUtil.memFree(this.customBlock);
        }
        this.frame.close();
    }

    private float[] readExpressionInput(String name) {
        AvelFrameLayout.Member member = AvelFrameLayout.member(name);
        if (member == null) {
            return this.biomes.lookup(name);
        }
        float[] frameValue = this.frameInputsByName.get(name);
        if (frameValue == null) {
            frameValue = new float[AvelFrameWriter.componentCount(member.type())];
            this.frameInputsByName.put(name, frameValue);
        }
        this.frame.readInto(member, frameValue);
        return frameValue;
    }

    private float frameTimeSeconds() {
        return this.frame.scalarAt(FRAME_TIME_OFFSET);
    }

    private void releasePartialCreation(ChaosGpuBuffer createdFrameBuffer, ByteBuffer createdCustomBlock) {
        if (createdFrameBuffer != null) {
            createdFrameBuffer.close();
        }
        if (createdCustomBlock != null) {
            MemoryUtil.memFree(createdCustomBlock);
        }
        this.frame.close();
    }

    private record BlockCopies(ChaosGpuBuffer frame, ChaosGpuBuffer custom) {
        public void close() {
            this.frame.close();
            if (this.custom != null) {
                this.custom.close();
            }
        }
    }
}
