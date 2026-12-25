//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.runtime.program.AvelGraphProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramVariant;
import dev.elifian.avel.common.runtime.program.AvelSlotDeclaration;
import dev.elifian.avel.common.runtime.texture.target.AvelGraphTextures;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.AvelGlTestExecutors;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlExecutor;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.system.MemoryUtil;

/**
 * Runs a small plan for three frames on a hidden GL 4.6 core context and reads the results back: a pair that
 * accumulates through flips, a history ring read one frame back, a mip chain sampled at its last level, a compute pass
 * writing an image through a scaled dispatch, and a pass drawn into one quadrant through viewport and scissor. A second
 * test swaps plans between frames and checks what the new plan takes over.
 */
class AvelFrameExecutorGlTest {
    private static final int SIZE = 4;
    private static final int FRAMES = 3;
    private static final float TOLERANCE = 0.01f;
    private static final String FULLSCREEN = "#version 330 core\nvoid main() { vec2 corner = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2); gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0); }\n";
    private static final AvelGraphSize FIXED = new AvelGraphSize.Fixed(SIZE, SIZE, 1);
    /** Pinned so the compiler keeps nodes whose results only the test reads back. */
    private static final AvelGraphPin KEPT = new AvelGraphPin.Classic(List.of(), false);

    @TempDir
    Path programCache;

    @Test
    void runsThreeFramesOfPairsHistoryMipsComputeAndViewport() {
        AvelGlTestExecutors.run(this.programCache, AvelFrameExecutorGlTest::runFrames);
    }

    @Test
    void planSwapContinuesPairsAndHistoryInTheTexturesItTakesOver() {
        AvelGlTestExecutors.run(this.programCache, AvelFrameExecutorGlTest::swapPlans);
    }

    private static void runFrames(ChaosGlExecutor executor) {
        List<String> problems = new ArrayList<>();
        AvelGraphPipeline pipeline = pipeline();
        AvelFramePlan plan = AvelGraphCompiler.compile(pipeline, "minecraft:overworld");
        Map<String, AvelGraphProgram> programs = programs(executor);
        AvelPlanState state = plan.newState();
        AvelFrameResources frameResources = new AvelFrameResources();
        try (AvelGraphTextures textures = new AvelGraphTextures(executor, plan, problems::add); AvelGraphEffects effects = new AvelGraphEffects()) {
            textures.resize(SIZE, SIZE, SIZE, SIZE, view -> SIZE);
            AvelPlanBinding binding = new AvelPlanBinding(plan, pipeline.views(), textures, frameResources, shader -> programs.get(shader.program()), effects, executor, problems::add);
            AvelPassRecorder recorder = new AvelPassRecorder(executor, binding, state, textures, frameResources);
            AvelFrameExecutor frames = new AvelFrameExecutor(plan, state, recorder, AvelFrameExecutor.Listener.NONE);
            for (int frame = 0; frame < FRAMES; frame++) {
                frames.enterPhase(AvelWorldPhase.FRAME_BEGIN);
                frames.enterPhase(AvelWorldPhase.FINAL);
                if (frame == FRAMES - 1) assertResults(executor, plan, state, textures);
                frames.enterPhase(AvelWorldPhase.FRAME_END);
                executor.endFrame();
                executor.flushDeletions();
            }
            recorder.close();
            binding.close();
        } finally {
            for (AvelGraphProgram program : programs.values()) program.close();
        }
        assertEquals(List.of(), problems);
    }

    /**
     * Runs two frames of a plan, swaps in a plan with one more resource ahead of the others and runs the last frame
     * there: the pair and the history ring end as if one plan had run all three frames.
     */
    private static void swapPlans(ChaosGlExecutor executor) {
        List<String> problems = new ArrayList<>();
        Map<String, AvelGraphProgram> programs = programs(executor);
        AvelFrameResources frameResources = new AvelFrameResources();
        try (AvelGraphEffects effects = new AvelGraphEffects()) {
            AvelPlanInstance first = instance(executor, swapPipeline(false), frameResources, programs, effects, problems);
            for (int frame = 0; frame < FRAMES - 1; frame++) {
                runFrame(frameResources, first);
                endFrame(executor, first);
            }
            AvelPlanInstance second = instance(executor, swapPipeline(true), frameResources, programs, effects, problems);
            second.continueFrom(first);
            second.textures().resize(SIZE, SIZE, SIZE, SIZE, view -> SIZE);
            first.close();
            runFrame(frameResources, second);
            assertTexel(0.75f, read(executor, second.plan(), second.state(), second.textures(), "acc"), 0, 0, "pair accumulated over the swap");
            assertTexel(0.375f, read(executor, second.plan(), second.state(), second.textures(), "hist"), 0, 0, "history read across the swap");
            assertTexel(1.0f, read(executor, second.plan(), second.state(), second.textures(), "fresh"), 0, 0, "resource of the new plan");
            endFrame(executor, second);
            second.close();
        } finally {
            for (AvelGraphProgram program : programs.values()) program.close();
        }
        assertEquals(List.of(), problems);
    }

    private static AvelPlanInstance instance(ChaosGpuExecutor executor, AvelGraphPipeline pipeline, AvelFrameResources frameResources, Map<String, AvelGraphProgram> programs, AvelGraphEffects effects, List<String> problems) {
        AvelFramePlan plan = AvelGraphCompiler.compile(pipeline, "minecraft:overworld");
        AvelPlanInstance instance = new AvelPlanInstance(executor, plan, pipeline.views(), frameResources, shader -> programs.get(shader.program()), effects, AvelFrameExecutor.Listener.NONE, problems::add);
        instance.textures().resize(SIZE, SIZE, SIZE, SIZE, view -> SIZE);
        return instance;
    }

    private static void runFrame(AvelFrameResources frameResources, AvelPlanInstance instance) {
        instance.walk().enterPhase(AvelWorldPhase.FRAME_BEGIN);
        instance.walk().enterPhase(AvelWorldPhase.FINAL);
    }

    private static void endFrame(ChaosGlExecutor executor, AvelPlanInstance instance) {
        instance.walk().enterPhase(AvelWorldPhase.FRAME_END);
        executor.endFrame();
        executor.flushDeletions();
    }

    private static void assertResults(ChaosGpuExecutor executor, AvelFramePlan plan, AvelPlanState state, AvelGraphTextures textures) {
        assertTexel(0.75f, read(executor, plan, state, textures, "acc"), 0, 0, "pair accumulated over three frames");
        assertTexel(0.375f, read(executor, plan, state, textures, "hist"), 0, 0, "history read one frame back");
        assertTexel(0.5f, read(executor, plan, state, textures, "mipOut"), 0, 0, "last mip level of a half white texture");
        float[] image = read(executor, plan, state, textures, "img");
        assertTexel(0.5f, image, 3, 0, "compute image red");
        assertTexel(0.25f, image, 3, 1, "compute image green");
        float[] corner = read(executor, plan, state, textures, "vp");
        assertTexel(1.0f, corner, SIZE * SIZE - 1, 0, "texel inside the viewport");
        assertTexel(0.0f, corner, 0, 0, "texel outside the viewport");
        assertTexel(0.0f, corner, SIZE - 1, 0, "texel inside the viewport column but below it");
    }

    private static float[] read(ChaosGpuExecutor executor, AvelFramePlan plan, AvelPlanState state, AvelGraphTextures textures, String resource) {
        ChaosGpuTexture texture = (ChaosGpuTexture) textures.current(plan.resourceIndex(resource), state);
        FloatBuffer texels = MemoryUtil.memAllocFloat(texture.width() * texture.height() * 4);
        try {
            executor.readTexture(texture, texels);
            float[] values = new float[texels.capacity()];
            texels.get(values);
            return values;
        } finally {
            MemoryUtil.memFree(texels);
        }
    }

    private static void assertTexel(float expected, float[] texels, int texel, int channel, String what) {
        assertEquals(expected, texels[texel * 4 + channel], TOLERANCE, what);
    }

    private static AvelGraphPipeline pipeline() {
        List<AvelGraphResource> resources = List.of(
                texture("acc"),
                texture("hist").withHistory(1),
                AvelGraphResource.Texture.of("mip", "RGBA8", new AvelGraphSize.Fixed(8, 8, 1)).withMipLevels(0).withClear(AvelGraphClear.KEEP),
                texture("mipOut"),
                texture("img"),
                texture("vp"));
        List<AvelGraphNode> nodes = List.of(
                screen("accumulate", AvelGraphAccess.sampled("acc"), AvelGraphAccess.color("acc")).withPin(new AvelGraphPin.Classic(List.of("acc"), true)),
                screen("history", AvelGraphAccess.previous("hist", 1), AvelGraphAccess.color("hist")),
                screen("fillMip", AvelGraphAccess.color("mip")),
                AvelGraphNode.of("mips", new AvelGraphWork.Mipmaps(), AvelGraphAccess.of("mip", AvelGraphUsage.MIPMAP)).withPin(KEPT),
                screen("sampleMip", AvelGraphAccess.sampled("mip"), AvelGraphAccess.color("mipOut")),
                AvelGraphNode.of("imageWrite", new AvelGraphWork.Compute(AvelGraphShader.of("imageWrite"), new AvelGraphDispatch.Scaled(1.0f, 1.0f)), AvelGraphAccess.of("img", AvelGraphUsage.STORAGE_WRITE)).withPin(KEPT),
                AvelGraphNode.of("corner", new AvelGraphWork.Fullscreen(AvelGraphShader.of("corner"), AvelGraphRaster.SCREEN, new AvelGraphViewport(0.5f, 0.5f, 0.5f), false), AvelGraphAccess.color("vp")).withPin(KEPT));
        return new AvelGraphPipeline(List.of(new AvelGraphView.Camera("camera")), resources, nodes, List.of());
    }

    /** The pair and the history ring of {@link #pipeline}; withFresh puts a new resource first, moving every index. */
    private static AvelGraphPipeline swapPipeline(boolean withFresh) {
        List<AvelGraphResource> resources = new ArrayList<>();
        List<AvelGraphNode> nodes = new ArrayList<>();
        if (withFresh) {
            resources.add(texture("fresh"));
            nodes.add(screen("fresh", AvelGraphAccess.color("fresh")));
        }
        resources.add(texture("acc"));
        resources.add(texture("hist").withHistory(1));
        nodes.add(screen("accumulate", AvelGraphAccess.sampled("acc"), AvelGraphAccess.color("acc")).withPin(new AvelGraphPin.Classic(List.of("acc"), true)));
        nodes.add(screen("history", AvelGraphAccess.previous("hist", 1), AvelGraphAccess.color("hist")));
        return new AvelGraphPipeline(List.of(new AvelGraphView.Camera("camera")), resources, nodes, List.of());
    }

    private static AvelGraphResource.Texture texture(String id) {
        return AvelGraphResource.Texture.of(id, "RGBA16F", FIXED).withClear(AvelGraphClear.KEEP);
    }

    private static AvelGraphNode screen(String id, AvelGraphAccess... accesses) {
        return new AvelGraphNode(id, AvelGraphWork.Fullscreen.of(AvelGraphShader.of(id)), List.of(accesses), AvelGraphCondition.ALWAYS, KEPT, true);
    }

    private static Map<String, AvelGraphProgram> programs(ChaosGpuExecutor executor) {
        Map<String, AvelGraphProgram> programs = new HashMap<>();
        programs.put("accumulate", draw(executor, "accumulate", "uniform sampler2D acc; out vec4 color; void main() { color = texelFetch(acc, ivec2(gl_FragCoord.xy), 0) + vec4(0.25, 0.0, 0.0, 0.0); }", "acc", sampled("acc", 0)));
        programs.put("history", draw(executor, "history", "uniform sampler2D hist; out vec4 color; void main() { color = texelFetch(hist, ivec2(gl_FragCoord.xy), 0) + vec4(0.125, 0.0, 0.0, 0.0); }", "hist", sampled("hist", 1)));
        programs.put("fillMip", draw(executor, "fillMip", "out vec4 color; void main() { color = gl_FragCoord.x < 4.0 ? vec4(1.0) : vec4(0.0); }", "mip"));
        programs.put("sampleMip", draw(executor, "sampleMip", "uniform sampler2D mip; out vec4 color; void main() { color = textureLod(mip, vec2(0.5), 3.0); }", "mipOut", sampled("mip", 0)));
        programs.put("corner", draw(executor, "corner", "out vec4 color; void main() { color = vec4(1.0); }", "vp"));
        programs.put("fresh", draw(executor, "fresh", "out vec4 color; void main() { color = vec4(1.0); }", "fresh"));
        String compute = "#version 430 core\nlayout(local_size_x = 4, local_size_y = 4) in; layout(rgba16f, binding = 0) writeonly uniform image2D img; void main() { imageStore(img, ivec2(gl_GlobalInvocationID.xy), vec4(0.5, 0.25, 0.125, 1.0)); }\n";
        ChaosGpuPipeline pipeline = executor.createPipeline(ChaosGpuPipelineDescriptor.compute("imageWrite", ChaosGpuShaderSource.raw("imageWrite", compute)));
        AvelSlotDeclaration image = new AvelSlotDeclaration("img", ChaosGpuBindings.Kind.IMAGE, 0, -1, false, true, null, 0);
        programs.put("imageWrite", new TestProgram("imageWrite", new AvelProgramVariant.Linked(pipeline, List.of(), List.of(image), 4, 4, 1)));
        return programs;
    }

    /** Declares a sampler whose unit the binding assigns; the location is filled in once the pipeline is linked. */
    private static AvelSlotDeclaration sampled(String resource, int age) {
        return new AvelSlotDeclaration(resource, ChaosGpuBindings.Kind.TEXTURE_2D, AvelSlotDeclaration.ASSIGNED, -1, false, false, null, age);
    }

    private static AvelGraphProgram draw(ChaosGpuExecutor executor, String name, String fragment, String output, AvelSlotDeclaration... samplers) {
        ChaosGpuPipeline pipeline = executor.createPipeline(ChaosGpuPipelineDescriptor.draw(name, ChaosGpuShaderSource.raw(name + " vertex", FULLSCREEN), ChaosGpuShaderSource.raw(name, "#version 330 core\n" + fragment + "\n")));
        List<AvelSlotDeclaration> slots = new ArrayList<>();
        for (AvelSlotDeclaration sampler : samplers) slots.add(new AvelSlotDeclaration(sampler.name(), sampler.kind(), sampler.binding(), pipeline.uniform(sampler.name()), false, false, null, sampler.age()));
        return new TestProgram(name, AvelProgramVariant.Linked.draw(pipeline, List.of(output), slots));
    }

    private record TestProgram(String name, AvelProgramVariant.Linked variant) implements AvelGraphProgram {
        @Override
        public AvelGraphShader shader() {
            return AvelGraphShader.of(this.name);
        }

        @Override
        public AvelProgramVariant draw(AvelDrawKey key, int elementSet, boolean isShadow) {
            throw new UnsupportedOperationException("The test plan has no scene draws");
        }

        @Override
        public AvelProgramVariant pass(int elementSet) {
            return this.variant;
        }

        @Override
        public void close() {
            this.variant.pipeline().close();
        }
    }
}
