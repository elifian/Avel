package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanAccess;
import dev.elifian.avel.common.graph.AvelPlanAttachment;
import dev.elifian.avel.common.graph.AvelPlanBarrier;
import dev.elifian.avel.common.graph.AvelPlanInputs;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.runtime.region.AvelRegionWindows;
import dev.elifian.avel.common.runtime.texture.target.AvelGraphTextures;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuAccess;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuColorAttachment;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuDepthAttachment;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuLoadAction;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPassDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuStoreAction;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTransitions;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Records the steps {@link AvelFrameExecutor} decides to run onto a {@link ChaosGpuExecutor}: barriers, clears, draw and
 * compute passes, copies, mip chains, effects and free scene draws.
 *
 * <p>After the first frames nothing allocates: render pass descriptors are kept per step and keyed by the variant and
 * the textures they attach, which change only with pair sides, history rotation and resizes.
 *
 * <p>Render thread only. Owns the render targets of scene steps and closes them in {@link #close()}; textures, slot
 * tables and programs belong to the {@link AvelGraphTextures} and {@link AvelPlanBinding} it records from.
 */
public final class AvelPassRecorder implements AvelPlanWork {
    private static final int ALL_SHADER_STAGES = ChaosGpuAccess.VERTEX_STAGE | ChaosGpuAccess.FRAGMENT_STAGE | ChaosGpuAccess.COMPUTE_STAGE;
    private static final int GRAPHICS_STAGES = ChaosGpuAccess.VERTEX_STAGE | ChaosGpuAccess.FRAGMENT_STAGE;
    private static final AvelGraphUsage[] USAGES = AvelGraphUsage.values();
    /** Accesses by [texture 0, buffer 1][usage]: the source side of a barrier, from any shader stage. */
    private static final ChaosGpuAccess[][] SOURCE_ACCESS = accessTable(ALL_SHADER_STAGES);
    private static final ChaosGpuAccess[][] GRAPHICS_ACCESS = accessTable(GRAPHICS_STAGES);
    private static final ChaosGpuAccess[][] COMPUTE_ACCESS = accessTable(ChaosGpuAccess.COMPUTE_STAGE);
    /** Both sides of every pair a step attaches, each also loading for window replays. */
    private static final int CACHED_DESCRIPTORS = 8;
    /** Scene targets kept per step: live attachments plus the shadow caster cache's front, back and translucent sets. */
    private static final int CACHED_TARGETS = 6;
    private static final int MAX_COLOR_ATTACHMENTS = 16;
    /** Draw buffer lists 0..n-1 by n, shared by every scene target. */
    private static final int[][] DRAW_BUFFERS = drawBufferLists();
    private static final float FAR_DEPTH = 1.0f;
    private static final AvelSlotTable.BatchTexture[] BATCH_TEXTURES = AvelSlotTable.BatchTexture.values();
    /** Every kind of earlier shader, texture and command write, waited for before each step under the fullBarriers setting. */
    private static final int FULL_BARRIER = ChaosGpuBarrier.SHADER_IMAGE_ACCESS | ChaosGpuBarrier.TEXTURE_FETCH | ChaosGpuBarrier.SHADER_STORAGE | ChaosGpuBarrier.TEXTURE_UPDATE | ChaosGpuBarrier.COMMAND;

    private final ChaosGpuExecutor executor;
    private final AvelFramePlan plan;
    private final AvelPlanState state;
    private final AvelGraphTextures textures;
    private final AvelFrameResources frameResources;
    private final AvelPlanBinding binding;
    private final @Nullable AvelPlanStep.Run[] runs;
    private final String[] labels;
    private final @Nullable DescriptorCache[] descriptors;
    private final @Nullable TargetCache[] targets;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuTransitions transitions = new ChaosGpuTransitions();
    /** Textures scene sources attach in place of a resource's plan texture, by resource; set only inside a source's draw. */
    private final @Nullable ChaosGpuTexture[] redirects;
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final StepContext context = new StepContext();
    private final WindowReplay windowReplay = new WindowReplay();
    private final float[] fog = new float[4];
    private final int white;
    private @Nullable AvelRegionWindows windows;
    private boolean isFullBarriers;
    private int elementSet;
    private int sceneStep = -1;

    public AvelPassRecorder(ChaosGpuExecutor executor, AvelPlanBinding binding, AvelPlanState state, AvelGraphTextures textures, AvelFrameResources frameResources) {
        this.executor = executor;
        this.plan = binding.plan();
        this.state = state;
        this.textures = textures;
        this.frameResources = frameResources;
        this.binding = binding;
        List<AvelPlanStep> steps = this.plan.steps();
        this.runs = new AvelPlanStep.Run[steps.size()];
        this.labels = new String[steps.size()];
        this.descriptors = new DescriptorCache[steps.size()];
        this.targets = new TargetCache[steps.size()];
        this.redirects = new ChaosGpuTexture[this.plan.resources().size()];
        for (int step = 0; step < steps.size(); step++) {
            if (!(steps.get(step) instanceof AvelPlanStep.Run run)) continue;
            this.runs[step] = run;
            this.labels[step] = "avel " + run.node().id();
            if (run.node().work() instanceof AvelGraphWork.Fullscreen) this.descriptors[step] = new DescriptorCache();
            if (run.node().work() instanceof AvelGraphWork.SceneDraw) this.targets[step] = new TargetCache();
        }
        this.white = frameResources.fixedIndex(AvelFrameResources.WHITE);
    }

    /** Selects the element variant set programs are asked for; set once per frame before the walk. */
    public void setElementSet(int elementSet) {
        this.elementSet = elementSet;
    }

    public int elementSet() {
        return this.elementSet;
    }

    /** Sets the fog color that {@code Fog} clears write this frame. */
    public void setFog(float red, float green, float blue, float alpha) {
        this.fog[0] = red;
        this.fog[1] = green;
        this.fog[2] = blue;
        this.fog[3] = alpha;
    }

    /** Makes every step also wait for all earlier GPU work; the fullBarriers setting, for finding a missing barrier. */
    public void setFullBarriers(boolean isFullBarriers) {
        this.isFullBarriers = isFullBarriers;
    }

    /** Sets the region windows windowed fullscreen steps replay over; null where the host draws no region views. */
    public void setRegionWindows(@Nullable AvelRegionWindows windows) {
        this.windows = windows;
    }

    /** Returns the free scene step whose source is drawing, or -1; its scene table is the one {@code stepDraw} serves. */
    public int sceneStep() {
        return this.sceneStep;
    }

    /**
     * Points an open pass at the attachments of a scene binding's step, color targets in the variant's output order with
     * sequential draw buffers, and returns the target, whose size the caller's viewport follows. The target is the
     * recorder's and stays valid until the textures are recreated. A non-null {@code depth} replaces the step's depth
     * attachment: geometry sources draw into their own depth.
     */
    public ChaosGpuRenderTarget attach(ChaosGpuRenderPass pass, AvelDrawBinding binding, @Nullable ChaosGpuTexture depth) {
        ChaosGpuRenderTarget target = this.targets[binding.step()].get(binding, depth);
        pass.setRenderTarget(target);
        pass.setDrawBuffers(DRAW_BUFFERS[binding.colorAttachments().length]);
        return target;
    }

    /** Closes the scene targets; the recorder is unusable afterwards. */
    public void close() {
        for (TargetCache cache : this.targets) {
            if (cache != null) cache.release();
        }
    }

    @Override
    public void beginFree() {
        this.executor.captureHostState(this.hostState, AvelGraphTextures.HOST_PARTS);
    }

    @Override
    public void endFree() {
        this.executor.restoreHostState(this.hostState);
    }

    @Override
    public void run(int step) {
        AvelPlanStep.Run run = this.runs[step];
        AvelGraphWork work = run.node().work();
        boolean isCompute = work instanceof AvelGraphWork.Compute;
        transition(run.barriers(), isCompute ? COMPUTE_ACCESS : GRAPHICS_ACCESS);
        if (work instanceof AvelGraphWork.Fullscreen fullscreen) {
            fullscreen(step, run, fullscreen);
        } else if (work instanceof AvelGraphWork.Compute compute) {
            compute(step, run, compute);
        } else if (work instanceof AvelGraphWork.Copy) {
            this.executor.copyTexture(texture(run, AvelGraphUsage.COPY_SOURCE), texture(run, AvelGraphUsage.COPY_TARGET));
        } else if (work instanceof AvelGraphWork.Mipmaps) {
            this.executor.generateMipmaps(texture(run, AvelGraphUsage.MIPMAP));
        } else if (work instanceof AvelGraphWork.External) {
            this.binding.effect(step).run(this.context.at(run));
        } else if (work instanceof AvelGraphWork.SceneDraw scene) {
            this.sceneStep = step;
            this.binding.sceneSource(step).draw(scene, this.context.at(run));
            this.sceneStep = -1;
        }
    }

    @Override
    public void clear(int step) {
        AvelPlanStep.Clear clear = (AvelPlanStep.Clear) this.plan.steps().get(step);
        transition(clear.barriers(), GRAPHICS_ACCESS);
        for (int resource : clear.resources()) this.textures.clear(resource, this.plan.resources().get(resource).definition().clear().value(), this.fog, this.state);
    }

    @Override
    public void segmentBarriers(AvelGraphAnchor anchor) {
        transition(this.plan.segment(anchor).barriers(), GRAPHICS_ACCESS);
    }

    @Override
    public void memberBarriers(int step) {
        transition(this.runs[step].barriers(), GRAPHICS_ACCESS);
    }

    /**
     * Binds a slot table's resources for a step into an open pass whose pipeline is set, and writes the units of
     * assigned samplers into their uniforms.
     *
     * @param batch the host batch a scene draw binds for, or null outside scene draws
     */
    public void bind(ChaosGpuPass pass, int step, AvelSlotTable slots, @Nullable AvelHostBatch batch) {
        ChaosGpuBindings bindings = this.bindings.clear();
        AvelPlanStep.Run run = this.runs[step];
        for (int slot = 0; slot < slots.size(); slot++) {
            ChaosGpuResource resource = resource(run, slots, slot, batch);
            int unit = slots.binding(slot);
            switch (slots.kind(slot)) {
                case STORAGE -> bindings.storage(unit, (ChaosGpuBuffer) resource);
                case UNIFORM -> bindings.uniform(unit, (ChaosGpuBuffer) resource);
                case FEEDBACK -> bindings.feedback(unit, (ChaosGpuBuffer) resource);
                case TEXTURE_BUFFER -> bindings.textureBuffer(unit, (ChaosGpuTexture) resource);
                case TEXTURE_1D -> bindings.texture1D(unit, (ChaosGpuTexture) resource);
                case TEXTURE_2D -> bindings.texture2D(unit, (ChaosGpuTexture) resource);
                case TEXTURE_3D -> bindings.texture3D(unit, (ChaosGpuTexture) resource);
                case TEXTURE_2D_ARRAY -> bindings.texture2DArray(unit, (ChaosGpuTexture) resource);
                case TEXTURE_CUBE -> bindings.textureCube(unit, (ChaosGpuTexture) resource);
                case IMAGE -> bindings.image(unit, (ChaosGpuTexture) resource, 0, slots.writes(slot), slots.format(slot));
                case SAMPLER -> {
                }
            }
            if (slots.sampler(slot) != null) bindings.sampler(unit, slots.sampler(slot));
            if (slots.uniform(slot) >= 0) pass.uniformInt(slots.uniform(slot), unit);
        }
        pass.bind(bindings);
    }

    private ChaosGpuResource resource(AvelPlanStep.Run run, AvelSlotTable slots, int slot, @Nullable AvelHostBatch batch) {
        int index = slots.index(slot);
        return switch (slots.source(slot)) {
            case PLAN -> this.textures.resource(run.accesses().get(index), this.state);
            case FIXED -> this.frameResources.fixed(index);
            case FRAME -> this.frameResources.frame(index);
            case BATCH -> batchTexture(BATCH_TEXTURES[index], batch);
            case SHADER_TEXTURE -> shaderTexture(index, batch);
        };
    }

    private ChaosGpuResource batchTexture(AvelSlotTable.BatchTexture texture, AvelHostBatch batch) {
        return switch (texture) {
            case ALBEDO -> batchAlbedo(batch);
            case NORMALS -> this.frameResources.materialMaps().normals(batch.albedo());
            case SPECULAR -> this.frameResources.materialMaps().specular(batch.albedo());
        };
    }

    /** The texture the host bound for its own shader: the batch's, else the global one; white where the host has none. */
    private ChaosGpuResource shaderTexture(int index, @Nullable AvelHostBatch batch) {
        ChaosGpuTexture texture = batch == null ? null : batch.shaderTexture(index);
        if (texture == null) texture = this.executor.hostGlobals().shaderTexture(index);
        return texture != null ? texture : this.frameResources.fixed(this.white);
    }

    /** The batch's albedo, or the white texture for a batch that binds none. */
    private ChaosGpuResource batchAlbedo(AvelHostBatch batch) {
        ChaosGpuTexture albedo = batch.albedo();
        return albedo != null ? albedo : this.frameResources.fixed(this.white);
    }

    private void fullscreen(int step, AvelPlanStep.Run run, AvelGraphWork.Fullscreen work) {
        AvelPlanBinding.PassVariant variant = this.binding.passVariant(step, this.elementSet);
        clearFog(run, variant);
        ChaosGpuRenderPassDescriptor descriptor = this.descriptors[step].get(step, run, variant, false, null);
        ChaosGpuRenderState renderState = variant.renderState;
        viewport(renderState, work.viewport(), descriptor.width(), descriptor.height());
        if (isReplayed(work, descriptor)) {
            this.windowReplay.replay(step, run, variant, descriptor);
            return;
        }
        draw(step, descriptor, variant, renderState);
    }

    /** Window rectangles are in render pixels, so only full-viewport steps into render-sized targets replay over them. */
    private boolean isReplayed(AvelGraphWork.Fullscreen work, ChaosGpuRenderPassDescriptor descriptor) {
        if (!work.isWindowed() || this.windows == null || this.windows.count() == 0 || !work.viewport().isFull()) return false;
        return descriptor.width() == this.textures.renderWidth() && descriptor.height() == this.textures.renderHeight();
    }

    private void draw(int step, ChaosGpuRenderPassDescriptor descriptor, AvelPlanBinding.PassVariant variant, ChaosGpuRenderState renderState) {
        try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(descriptor)) {
            pass.setPipeline(variant.variant.pipeline());
            pass.setRenderState(renderState);
            bind(pass, step, variant.slots, null);
            pass.drawFullscreen();
        }
    }

    /** Fog clears can't fold into a load action, whose color is fixed when the descriptor is built. */
    private void clearFog(AvelPlanStep.Run run, AvelPlanBinding.PassVariant variant) {
        for (int position : variant.colorAttachments) {
            AvelPlanAttachment attachment = run.attachments().get(position);
            if (attachment.load() == AvelPlanAttachment.Load.CLEAR && clearValue(attachment) instanceof AvelGraphClear.Fog) this.textures.clear(attachment.access(), AvelGraphClear.FOG, this.fog, this.state);
        }
    }

    private static void viewport(ChaosGpuRenderState state, AvelGraphViewport viewport, int width, int height) {
        if (viewport.isFull()) {
            state.viewport(0, 0, width, height).noScissor();
            return;
        }
        int x = (int) (viewport.x() * width);
        int y = (int) (viewport.y() * height);
        int viewportWidth = (int) (viewport.scale() * width);
        int viewportHeight = (int) (viewport.scale() * height);
        state.viewport(x, y, viewportWidth, viewportHeight).scissor(x, y, viewportWidth, viewportHeight);
    }

    private void compute(int step, AvelPlanStep.Run run, AvelGraphWork.Compute work) {
        AvelPlanBinding.PassVariant variant = this.binding.passVariant(step, this.elementSet);
        try (ChaosGpuComputePass pass = this.executor.beginComputePass(this.labels[step])) {
            pass.setPipeline(variant.variant.pipeline());
            bind(pass, step, variant.slots, null);
            AvelGraphDispatch dispatch = work.dispatch();
            if (dispatch instanceof AvelGraphDispatch.Groups groups) {
                pass.dispatch(groups.x(), groups.y(), groups.z());
            } else if (dispatch instanceof AvelGraphDispatch.Scaled scaled) {
                pass.dispatch(groups(this.textures.renderWidth(), scaled.x(), variant.variant.localSizeX()), groups(this.textures.renderHeight(), scaled.y(), variant.variant.localSizeY()), 1);
            } else if (dispatch instanceof AvelGraphDispatch.ShadowScaled scaled) {
                int resolution = this.textures.shadowResolution(scaled.view());
                pass.dispatch(groups(resolution, scaled.x(), variant.variant.localSizeX()), groups(resolution, scaled.y(), variant.variant.localSizeY()), 1);
            } else {
                AvelGraphDispatch.Indirect indirect = (AvelGraphDispatch.Indirect) dispatch;
                pass.dispatchIndirect((ChaosGpuBuffer) resource(run, AvelGraphUsage.INDIRECT), indirect.offset());
            }
        }
    }

    /** Groups covering size scaled by scale, with invocations of localSize each. */
    private static int groups(int size, float scale, int localSize) {
        int invocations = (int) Math.ceil(size * scale);
        return (invocations + localSize - 1) / localSize;
    }

    /** Issues the barriers as one batch: a transition per source usage, into the barrier access as the target table sees it. */
    private void transition(List<AvelPlanBarrier> barriers, ChaosGpuAccess[][] targets) {
        if (this.isFullBarriers) this.executor.barrier(FULL_BARRIER);
        if (barriers.isEmpty()) return;
        for (int i = 0; i < barriers.size(); i++) {
            AvelPlanBarrier barrier = barriers.get(i);
            ChaosGpuResource resource = this.textures.resource(barrier.access(), this.state);
            int kind = resource instanceof ChaosGpuBuffer ? 1 : 0;
            ChaosGpuAccess target = targets[kind][barrier.access().usage().ordinal()];
            for (AvelGraphUsage usage : USAGES) {
                if (barrier.hasSource(usage)) this.transitions.add(resource, SOURCE_ACCESS[kind][usage.ordinal()], target);
            }
        }
        this.executor.transition(this.transitions);
        this.transitions.clear();
    }

    private ChaosGpuTexture texture(AvelPlanStep.Run run, AvelGraphUsage usage) {
        return (ChaosGpuTexture) resource(run, usage);
    }

    /** Returns the resource of the step's first access with usage; the compiler gives copy, mipmap and indirect steps exactly one. */
    private ChaosGpuResource resource(AvelPlanStep.Run run, AvelGraphUsage usage) {
        List<AvelPlanAccess> accesses = run.accesses();
        for (int i = 0; i < accesses.size(); i++) {
            if (accesses.get(i).usage() == usage) return this.textures.resource(accesses.get(i), this.state);
        }
        throw new IllegalStateException("Node " + run.node().id() + " has no " + usage + " access");
    }

    private AvelGraphClear clearValue(AvelPlanAttachment attachment) {
        return this.plan.resources().get(attachment.access().resource()).definition().clear().value();
    }

    /** Draw buffers 0 to count - 1 in order, shared so passes set them without allocating. */
    public static int[] sequentialDrawBuffers(int count) {
        return DRAW_BUFFERS[count];
    }

    private static int[][] drawBufferLists() {
        int[][] lists = new int[MAX_COLOR_ATTACHMENTS + 1][];
        for (int count = 0; count <= MAX_COLOR_ATTACHMENTS; count++) {
            lists[count] = new int[count];
            for (int i = 0; i < count; i++) lists[count][i] = i;
        }
        return lists;
    }

    private static ChaosGpuAccess[][] accessTable(int stages) {
        ChaosGpuAccess[][] table = new ChaosGpuAccess[2][USAGES.length];
        for (AvelGraphUsage usage : USAGES) {
            table[0][usage.ordinal()] = access(usage, false, stages);
            table[1][usage.ordinal()] = access(usage, true, stages);
        }
        return table;
    }

    private static ChaosGpuAccess access(AvelGraphUsage usage, boolean isBuffer, int stages) {
        return switch (usage) {
            case SAMPLED -> ChaosGpuAccess.sampled(stages);
            case STORAGE_READ -> isBuffer ? ChaosGpuAccess.storageRead(stages) : ChaosGpuAccess.imageRead(stages);
            case STORAGE_WRITE, STORAGE_READ_WRITE -> isBuffer ? ChaosGpuAccess.storageWrite(stages) : ChaosGpuAccess.imageWrite(stages);
            case COLOR_ATTACHMENT -> ChaosGpuAccess.COLOR_ATTACHMENT;
            case DEPTH_ATTACHMENT, DEPTH_READ -> ChaosGpuAccess.DEPTH_ATTACHMENT;
            case COPY_SOURCE -> ChaosGpuAccess.TRANSFER_READ;
            case COPY_TARGET, MIPMAP -> ChaosGpuAccess.TRANSFER_WRITE;
            case UNIFORM -> ChaosGpuAccess.uniform(stages);
            case INDIRECT -> ChaosGpuAccess.INDIRECT;
        };
    }

    /**
     * Render pass descriptors of one fullscreen step, at most {@link #CACHED_DESCRIPTORS}, keyed by variant, attached
     * textures, whether every attachment loads and the mask depth of a shaped region window. Dropped whole when the
     * textures are recreated.
     */
    private final class DescriptorCache {
        private final AvelPlanBinding.PassVariant[] variants = new AvelPlanBinding.PassVariant[CACHED_DESCRIPTORS];
        private final ChaosGpuTexture[][] attached = new ChaosGpuTexture[CACHED_DESCRIPTORS][];
        private final boolean[] loads = new boolean[CACHED_DESCRIPTORS];
        private final @Nullable ChaosGpuTexture[] masks = new ChaosGpuTexture[CACHED_DESCRIPTORS];
        private final ChaosGpuRenderPassDescriptor[] descriptors = new ChaosGpuRenderPassDescriptor[CACHED_DESCRIPTORS];
        private ChaosGpuTexture[] scratch = new ChaosGpuTexture[0];
        private int generation = -1;
        private int next;

        /**
         * @param loads makes every attachment load, for the passes after the first of a window replay
         * @param mask depth attached in place of none for a masked window pass; the variant has no depth attachment
         */
        ChaosGpuRenderPassDescriptor get(int step, AvelPlanStep.Run run, AvelPlanBinding.PassVariant variant, boolean loads, @Nullable ChaosGpuTexture mask) {
            if (this.generation != AvelPassRecorder.this.textures.generation()) {
                this.generation = AvelPassRecorder.this.textures.generation();
                Arrays.fill(this.variants, null);
            }
            int count = variant.colorAttachments.length + (variant.depthAttachment < 0 ? 0 : 1);
            if (this.scratch.length != count) this.scratch = new ChaosGpuTexture[count];
            for (int output = 0; output < variant.colorAttachments.length; output++) this.scratch[output] = attachedTexture(run, variant.colorAttachments[output]);
            if (variant.depthAttachment >= 0) this.scratch[count - 1] = attachedTexture(run, variant.depthAttachment);
            for (int i = 0; i < CACHED_DESCRIPTORS; i++) {
                if (this.variants[i] == variant && this.loads[i] == loads && this.masks[i] == mask && Arrays.equals(this.attached[i], this.scratch)) return this.descriptors[i];
            }
            int slot = this.next;
            this.next = (this.next + 1) % CACHED_DESCRIPTORS;
            this.variants[slot] = variant;
            this.loads[slot] = loads;
            this.masks[slot] = mask;
            this.attached[slot] = this.scratch.clone();
            this.descriptors[slot] = descriptor(AvelPassRecorder.this.labels[step], run, variant, this.attached[slot], loads, mask);
            return this.descriptors[slot];
        }

        private ChaosGpuTexture attachedTexture(AvelPlanStep.Run run, int position) {
            return AvelPassRecorder.this.textures.texture(run.attachments().get(position).access(), AvelPassRecorder.this.state);
        }

        private ChaosGpuRenderPassDescriptor descriptor(String label, AvelPlanStep.Run run, AvelPlanBinding.PassVariant variant, ChaosGpuTexture[] attached, boolean loads, @Nullable ChaosGpuTexture mask) {
            int colorCount = variant.colorAttachments.length;
            ChaosGpuColorAttachment[] colors = new ChaosGpuColorAttachment[colorCount];
            for (int output = 0; output < colorCount; output++) {
                AvelPlanAttachment attachment = run.attachments().get(variant.colorAttachments[output]);
                AvelGraphClear clear = clearValue(attachment);
                ChaosGpuLoadAction load = loads ? ChaosGpuLoadAction.LOAD : load(attachment, clear);
                if (clear instanceof AvelGraphClear.Color color) {
                    colors[output] = new ChaosGpuColorAttachment(attached[output], 0, 0, load, store(attachment), color.red(), color.green(), color.blue(), color.alpha());
                } else {
                    colors[output] = new ChaosGpuColorAttachment(attached[output], 0, 0, load, store(attachment), 0.0f, 0.0f, 0.0f, 0.0f);
                }
            }
            ChaosGpuDepthAttachment depth = null;
            if (variant.depthAttachment >= 0) {
                AvelPlanAttachment attachment = run.attachments().get(variant.depthAttachment);
                AvelGraphClear clear = clearValue(attachment);
                ChaosGpuLoadAction load = loads ? ChaosGpuLoadAction.LOAD : load(attachment, clear);
                depth = new ChaosGpuDepthAttachment(attached[colorCount], 0, 0, load, store(attachment), clear instanceof AvelGraphClear.Depth value ? value.depth() : FAR_DEPTH);
            } else if (mask != null) {
                depth = new ChaosGpuDepthAttachment(mask, 0, 0, ChaosGpuLoadAction.LOAD, ChaosGpuStoreAction.STORE, FAR_DEPTH);
            }
            return ChaosGpuRenderPassDescriptor.of(label, depth, colors);
        }

        /** A fog clear loads: {@link #clearFog} has cleared the texture before the pass. */
        private static ChaosGpuLoadAction load(AvelPlanAttachment attachment, AvelGraphClear clear) {
            return switch (attachment.load()) {
                case LOAD -> ChaosGpuLoadAction.LOAD;
                case CLEAR -> clear instanceof AvelGraphClear.Fog ? ChaosGpuLoadAction.LOAD : ChaosGpuLoadAction.CLEAR;
                case DONT_CARE -> ChaosGpuLoadAction.DONT_CARE;
            };
        }

        private static ChaosGpuStoreAction store(AvelPlanAttachment attachment) {
            return attachment.store() == AvelPlanAttachment.Store.STORE ? ChaosGpuStoreAction.STORE : ChaosGpuStoreAction.DONT_CARE;
        }
    }

    /**
     * Render targets of one scene step, at most {@link #CACHED_TARGETS}, keyed by the textures attached in output order,
     * so bindings of different programs with the same attachments share one; closed whole when the textures are recreated.
     */
    private final class TargetCache {
        private final ChaosGpuTexture[][] attached = new ChaosGpuTexture[CACHED_TARGETS][];
        private final @Nullable ChaosGpuRenderTarget[] targets = new ChaosGpuRenderTarget[CACHED_TARGETS];
        private ChaosGpuTexture[] colors = new ChaosGpuTexture[0];
        private @Nullable ChaosGpuTexture depth;
        private int generation = -1;
        private int next;

        ChaosGpuRenderTarget get(AvelDrawBinding binding, @Nullable ChaosGpuTexture depth) {
            if (this.generation != AvelPassRecorder.this.textures.generation()) {
                this.generation = AvelPassRecorder.this.textures.generation();
                release();
            }
            AvelPlanStep.Run run = AvelPassRecorder.this.runs[binding.step()];
            int[] order = binding.colorAttachments();
            if (this.colors.length != order.length) this.colors = new ChaosGpuTexture[order.length];
            for (int output = 0; output < order.length; output++) this.colors[output] = attachedTexture(run, order[output]);
            if (depth != null) this.depth = depth;
            else this.depth = binding.depthAttachment() < 0 ? null : attachedTexture(run, binding.depthAttachment());
            for (int i = 0; i < CACHED_TARGETS; i++) {
                ChaosGpuRenderTarget target = this.targets[i];
                if (target != null && target.depthAttachment() == this.depth && Arrays.equals(this.attached[i], this.colors)) return target;
            }
            int slot = this.next;
            this.next = (this.next + 1) % CACHED_TARGETS;
            if (this.targets[slot] != null) this.targets[slot].close();
            this.attached[slot] = this.colors.clone();
            this.targets[slot] = AvelPassRecorder.this.executor.createRenderTarget(AvelPassRecorder.this.labels[binding.step()], this.attached[slot], this.depth);
            return this.targets[slot];
        }

        void release() {
            for (int i = 0; i < CACHED_TARGETS; i++) {
                if (this.targets[i] != null) this.targets[i].close();
                this.targets[i] = null;
                this.attached[i] = null;
            }
        }

        private ChaosGpuTexture attachedTexture(AvelPlanStep.Run run, int position) {
            AvelPlanAccess access = run.attachments().get(position).access();
            ChaosGpuTexture redirect = AvelPassRecorder.this.redirects[access.resource()];
            return redirect != null ? redirect : AvelPassRecorder.this.textures.texture(access, AvelPassRecorder.this.state);
        }
    }

    /**
     * Replays a windowed fullscreen step over the region windows; one instance, retargeted per step. The first pass
     * keeps the step's load actions, later ones load what the earlier rectangles drew.
     */
    private final class WindowReplay implements AvelRegionWindows.Replay {
        private int step;
        private AvelPlanStep.Run run;
        private AvelPlanBinding.PassVariant variant;
        private ChaosGpuRenderPassDescriptor first;
        private ChaosGpuCompare depthCompare;
        private boolean hasDrawn;

        void replay(int step, AvelPlanStep.Run run, AvelPlanBinding.PassVariant variant, ChaosGpuRenderPassDescriptor first) {
            this.step = step;
            this.run = run;
            this.variant = variant;
            this.first = first;
            this.depthCompare = variant.renderState.depthCompare();
            this.hasDrawn = false;
            AvelPassRecorder.this.windows.replay(run.node().id(), first.width(), first.height(), this);
            variant.renderState.noScissor().depthTest(this.depthCompare);
        }

        /** A step with its own depth attachment can't take the mask depth and draws the whole rectangle instead. */
        @Override
        public void draw(int x, int y, int width, int height, AvelRegionWindows.Mask mask) {
            boolean isMasked = mask != AvelRegionWindows.Mask.NONE && this.variant.depthAttachment < 0;
            ChaosGpuTexture maskDepth = isMasked ? AvelPassRecorder.this.windows.maskDepth() : null;
            boolean isFirst = !this.hasDrawn && !isMasked;
            ChaosGpuRenderPassDescriptor descriptor = isFirst ? this.first : AvelPassRecorder.this.descriptors[this.step].get(this.step, this.run, this.variant, true, maskDepth);
            ChaosGpuRenderState state = this.variant.renderState.scissor(x, y, width, height);
            if (isMasked) {
                state.depthTest(mask == AvelRegionWindows.Mask.INSIDE ? ChaosGpuCompare.LESS : ChaosGpuCompare.GREATER);
            } else {
                state.depthTest(this.depthCompare);
            }
            AvelPassRecorder.this.draw(this.step, descriptor, this.variant, state);
            this.hasDrawn = true;
        }

        @Override
        public void carryOver(int x, int y, int width, int height) {
            AvelGraphTextures textures = AvelPassRecorder.this.textures;
            AvelPlanState state = AvelPassRecorder.this.state;
            List<Integer> flips = this.run.flipsAfter();
            for (int i = 0; i < flips.size(); i++) {
                int resource = flips.get(i);
                AvelPassRecorder.this.executor.copyTexture(textures.texture(resource, AvelPlanAccess.Side.CURRENT, state), textures.texture(resource, AvelPlanAccess.Side.NEXT, state), x, y, width, height);
            }
        }
    }

    /** The effect context of the step being recorded; one instance, retargeted per step. */
    private final class StepContext implements AvelEffectContext {
        private AvelPlanStep.Run run;

        StepContext at(AvelPlanStep.Run run) {
            this.run = run;
            return this;
        }

        @Override
        public AvelGraphNode node() {
            return this.run.node();
        }

        @Override
        public ChaosGpuExecutor executor() {
            return AvelPassRecorder.this.executor;
        }

        @Override
        public int accessCount() {
            return this.run.accesses().size();
        }

        @Override
        public AvelGraphUsage usage(int access) {
            return this.run.accesses().get(access).usage();
        }

        @Override
        public void redirect(int access, @Nullable ChaosGpuTexture texture) {
            AvelPassRecorder.this.redirects[this.run.accesses().get(access).resource()] = texture;
        }

        @Override
        public AvelGraphResource resource(int access) {
            return AvelPassRecorder.this.plan.resources().get(this.run.accesses().get(access).resource()).definition();
        }

        @Override
        public ChaosGpuTexture texture(int access) {
            return AvelPassRecorder.this.textures.texture(this.run.accesses().get(access), AvelPassRecorder.this.state);
        }

        @Override
        public ChaosGpuTextureFormat format(int access) {
            return AvelPassRecorder.this.textures.format(this.run.accesses().get(access).resource());
        }

        @Override
        public AvelPlanInputs inputs() {
            return AvelPassRecorder.this.state;
        }

        @Override
        public int renderWidth() {
            return AvelPassRecorder.this.textures.renderWidth();
        }

        @Override
        public int renderHeight() {
            return AvelPassRecorder.this.textures.renderHeight();
        }

        @Override
        public int screenWidth() {
            return AvelPassRecorder.this.textures.screenWidth();
        }

        @Override
        public int screenHeight() {
            return AvelPassRecorder.this.textures.screenHeight();
        }
    }
}
