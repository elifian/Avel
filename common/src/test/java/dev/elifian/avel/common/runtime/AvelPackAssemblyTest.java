package dev.elifian.avel.common.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelPlanResource;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.runtime.control.AvelPostEffectsImpl;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.control.scene.AvelElementControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.edit.AvelPipelineEdits;
import dev.elifian.avel.common.runtime.graph.AvelFrameExecutor;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import dev.elifian.avel.common.runtime.pack.AvelNativeSources;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.shadow.AvelShadowScene;
import dev.elifian.avel.common.runtime.texture.AvelFixedTextures;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.avel.common.runtime.uniform.AvelExpression;
import dev.elifian.avel.common.runtime.uniform.AvelStandardUniforms;
import dev.elifian.avel.common.shader.host.AvelHostTexture;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A pack assembled for the graph frame walks whole frames: every phase of two frames, on an executor that draws nothing. */
class AvelPackAssemblyTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final int SIZE = 4;
    private static final float FRAME_SECONDS = 1.0f / 60.0f;
    /** Every int the stub executor answers: a valid size, limit, count and location. */
    private static final int STUB_INT = 4096;
    private static final String SCREEN_VERTEX = """
            #version 120
            varying vec2 position;
            void main() {
                gl_Position = ftransform();
                position = gl_MultiTexCoord0.xy;
            }
            """;
    private static final String GEOMETRY_VERTEX = """
            #version 120
            varying vec2 texcoord;
            void main() {
                gl_Position = ftransform();
                texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
            }
            """;

    @TempDir
    Path packs;

    /** The biome tags of the frame uniforms read registries, which 1.20.1 creates only after a bootstrap. */
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void irisPackWalksTwoFrames() throws IOException {
        Path pack = this.packs.resolve("classic");
        writeClassicPack(pack);
        assertWalksTwoFrames(pack, "final");
    }

    @Test
    void nativeExampleWalksTwoFrames() throws IOException, URISyntaxException {
        Path pack = this.packs.resolve("native");
        Path example = Path.of(AvelPackAssemblyTest.class.getResource("/avelsl/pack/avel.json5").toURI()).getParent();
        copy(example, pack.resolve("shaders"));
        assertWalksTwoFrames(pack, null);
    }

    @Test
    void theExamplePackLetsNewChunksRiseOutOfTheBorderFogAndHidesAMissingOneAtOnce() throws IOException, URISyntaxException, AvelPackException {
        Path pack = this.packs.resolve("native");
        Path example = Path.of(AvelPackAssemblyTest.class.getResource("/avelsl/pack/avel.json5").toURI()).getParent();
        copy(example, pack.resolve("shaders"));
        AvelCustomUniforms uniforms;
        try (AvelPackSource source = AvelPackLoader.open(pack)) {
            uniforms = new AvelCustomUniforms(AvelPackLoader.load(source, Map.of(), null).properties(), List.of());
        }
        assertEquals(List.of(), uniforms.problems());
        float[] hostReach = {192.0f};
        AvelExpression.Scope scope = name -> name.equals("avelWorldReach") ? hostReach : new float[] {0.0f};
        ByteBuffer block = ByteBuffer.allocate(uniforms.blockSize());
        uniforms.evaluateExpressions(block, scope, FRAME_SECONDS);
        assertEquals(192.0f, uniforms.value("worldReach")[0]);

        hostReach[0] = 208.0f;
        uniforms.evaluateExpressions(block, scope, FRAME_SECONDS);
        assertTrue(uniforms.value("worldReach")[0] < 193.0f, "a new ring of chunks pops in at the border");
        for (int frame = 0; frame < 600; frame++) uniforms.evaluateExpressions(block, scope, FRAME_SECONDS);
        assertEquals(208.0f, uniforms.value("worldReach")[0], 0.1f);

        hostReach[0] = 150.0f;
        uniforms.evaluateExpressions(block, scope, FRAME_SECONDS);
        assertEquals(150.0f, uniforms.value("worldReach")[0], "a missing chunk shows for a frame");
    }

    @Test
    void onlyLiveOptionsReachTheRunningPlan() throws IOException, AvelPackException {
        Path pack = this.packs.resolve("live");
        write(pack, "avel.json5", "{ format: 2, source: \"pack.avsl\" }");
        write(pack, "pack.avsl", """
                option live float GLOW = 1.0 range(0.0, 2.0, 0.5);
                option live bool WAVES = true;
                option int STEPS = 2 values(2, 4);
                target sceneTex : RGBA16F;
                pass water when(WAVES) draws(terrain_translucent) {
                    vertex { position = vertex.position; }
                    fragment { sceneTex = vec4(1.0); }
                }
                pass final {
                    fragment { screen.color = texture(sceneTex, screen.uv) * GLOW * float(STEPS); }
                }
                """);
        List<String> problems = new ArrayList<>();
        try (AvelPackAssembly assembly = assemble(new StubGpu().executor, pack, new RunSteps(), problems)) {
            assembly.select(OVERWORLD, null, null);
            assembly.importSelected(true);
            assertEquals(List.of(), problems);
            assertTrue(assembly.adoptOptions(options(pack, Map.of("GLOW", "0.5"))));
            AvelPlanInstance instance = assembly.lifecycle().beginFrame(AvelPlanLifecycle.Budget.ALL, 0);
            assertEquals(0.5f, instance.state().parameter(instance.plan().parameterIndex("GLOW")));
            assertFalse(assembly.adoptOptions(options(pack, Map.of("GLOW", "0.5", "STEPS", "4"))));
            assertFalse(assembly.adoptOptions(options(pack, Map.of("GLOW", "0.5", "WAVES", "false"))), "a scene pass condition is folded at load");
            assertTrue(assembly.adoptOptions(options(pack, Map.of())));
            assertEquals(1.0, assembly.lifecycle().base().parameter("GLOW").value());
        }
    }

    @Test
    void computedUniformOfAnyModuleIsReadFromTheHostBlock() throws IOException {
        Path pack = this.packs.resolve("computed");
        write(pack, "avel.json5", "{ format: 2, source: \"pack.avsl\" }");
        write(pack, "weather.avsl", "uniform float gloom = smooth(1, rainStrength, 2, 2);\n");
        write(pack, "pack.avsl", """
                import "weather.avsl";
                pass final {
                    fragment { screen.color = vec4(gloom); }
                }
                """);
        List<String> problems = new ArrayList<>();
        StubGpu gpu = new StubGpu();
        try (AvelPackAssembly assembly = assemble(gpu.executor, pack, new RunSteps(), problems)) {
            assembly.select(OVERWORLD, null, null);
            assembly.importSelected(true);
            assembly.lifecycle().beginFrame(AvelPlanLifecycle.Budget.ALL, 0);
            assertEquals(List.of(), problems);
            assertTrue(gpu.pipelines.stream().filter(pipeline -> pipeline.fragment() != null).anyMatch(pipeline -> pipeline.fragment().text().contains("vec4(avel_custom.gloom)")), () -> gpu.pipelines.stream().map(ChaosGpuPipelineDescriptor::label).toList().toString());
        }
    }

    private static AvelOptionSet options(Path pack, Map<String, String> values) throws IOException, AvelPackException {
        try (AvelPackSource source = AvelPackLoader.open(pack)) {
            return AvelPackLoader.load(source, values, null).options();
        }
    }

    /** Assembles the pack, selects the overworld and walks two frames; finalNode names a node the walk must run, if any. */
    static void assertWalksTwoFrames(Path packDirectory, String finalNode) throws IOException {
        StubGpu gpu = new StubGpu();
        List<String> problems = new ArrayList<>();
        RunSteps runSteps = new RunSteps();
        try (AvelPackAssembly assembly = assemble(gpu.executor, packDirectory, runSteps, problems)) {
            ChaosGpuTexture gameTexture = gpu.executor.createTexture2D("game texture", ChaosGpuTextureFormat.RGBA8, SIZE, SIZE, 1);
            for (AvelHostTexture hostTexture : AvelHostTexture.values()) assembly.frameResources().addFrame(hostTexture.slName(), () -> gameTexture, gameTexture);
            assembly.select(OVERWORLD, null, null);
            assembly.importSelected(true);
            List<Integer> counts = new ArrayList<>();
            AvelPlanInstance bound = null;
            for (int frame = 0; frame < 2; frame++) {
                AvelPlanInstance instance = assembly.lifecycle().beginFrame(AvelPlanLifecycle.Budget.ALL, frame);
                assertNotNull(instance, () -> "no plan linked: " + problems);
                if (instance != bound) assembly.bound(instance);
                bound = instance;
                walkFrame(assembly, instance, gpu.executor, runSteps);
                counts.add(runSteps.ran.size());
                if (finalNode != null) assertTrue(runSteps.ranNode(instance, finalNode), () -> "the walk skipped " + finalNode + ": " + problems);
                runSteps.ran.clear();
            }
            assertTrue(counts.get(0) > 0, () -> "no step ran: " + problems);
            assertEquals(counts.get(0), counts.get(1), "both frames run the same steps");
            assertEquals(List.of(), problems);
        }
    }

    static AvelPackAssembly assemble(ChaosGpuExecutor executor, Path packDirectory, AvelFrameExecutor.Listener listener, List<String> problems) throws IOException {
        try (AvelPackSource source = AvelPackLoader.open(packDirectory)) {
            AvelPack pack = AvelPackLoader.load(source, Map.of(), null);
            AvelNativeSources nativeSources = pack.isNative() ? AvelNativeSources.read(source) : null;
            AvelOverrideClock clock = new AvelOverrideClock(() -> 0L);
            AvelSceneControlImpl scene = new AvelSceneControlImpl(clock);
            AvelStandardUniforms standardUniforms = new AvelStandardUniforms(pack, scene, new AvelElementControlImpl(clock, scene, problems::add), () -> 0, true);
            AvelCustomUniforms customUniforms = new AvelCustomUniforms(pack.properties(), List.of());
            AvelPipelineEdits playerEdits = AvelPipelineEdits.open(packDirectory.resolveSibling("config"), "test", null);
            AvelPackAssembly.Host host = new AvelPackAssembly.Host(executor, Runnable::run, standardUniforms, customUniforms, new AvelUniformBlocks(executor, customUniforms), new AvelFixedTextures(executor), new AvelFamilyInjections(List.of()), new AvelElementVariantSelector(null, element -> null), listener, inverseProjection -> null, null, (AvelShadowScene.Host) StubGpu.stub(AvelShadowScene.Host.class, new StubGpu()), new AvelPostEffectsImpl(clock), new AvelProgramControlImpl(clock), callback -> {
                throw new AssertionError("no mod passes are active");
            }, materials -> {}, List::of, AvelTestPrelude.BIOMES, false, null, playerEdits, problems::add);
            AvelGbufferLayout gbuffer = pack.contents().gbuffer();
            return new AvelPackAssembly(host, pack, AvelPackTextures.read(pack, source), gbuffer, nativeSources, new AvelPackAssembly.Settings(1.0f, false, false, 2048));
        } catch (AvelPackException exception) {
            throw new IOException(exception);
        }
    }

    /** Drives one frame the way the graph frame does, without the game: size, host targets, flags, every phase. */
    static void walkFrame(AvelPackAssembly assembly, AvelPlanInstance instance, ChaosGpuExecutor executor, RunSteps runSteps) {
        instance.textures().resize(SIZE, SIZE, SIZE, SIZE, assembly::shadowResolution);
        List<AvelPlanResource> resources = instance.plan().resources();
        for (int i = 0; i < resources.size(); i++) {
            if (resources.get(i).residency() != AvelPlanResource.Residency.HOST) continue;
            instance.textures().setHost(i, runSteps.hostTexture(executor, resources.get(i)));
        }
        instance.setFlag(AvelHostGraphIds.SHADOW_FRAME, true);
        instance.setFlag(AvelHostGraphIds.SETUP_FRAME, true);
        assembly.beginFrame(instance, true);
        for (AvelWorldPhase phase : AvelWorldPhase.values()) instance.walk().enterPhase(phase);
        assembly.lifecycle().endFrame();
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) Files.createDirectories(target);
                else Files.copy(file, target);
            }
        }
    }

    private static void write(Path pack, String path, String text) throws IOException {
        Path file = pack.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private static void writeClassicPack(Path pack) throws IOException {
        write(pack, "gbuffers_textured.vsh", GEOMETRY_VERTEX);
        write(pack, "gbuffers_textured.fsh", """
                #version 120
                uniform sampler2D texture;
                varying vec2 texcoord;
                void main() {
                /* DRAWBUFFERS:0 */
                    gl_FragData[0] = texture2D(texture, texcoord);
                }
                """);
        write(pack, "shadow.vsh", GEOMETRY_VERTEX);
        write(pack, "shadow.fsh", """
                #version 120
                uniform sampler2D texture;
                varying vec2 texcoord;
                void main() {
                    gl_FragData[0] = texture2D(texture, texcoord);
                }
                """);
        write(pack, "composite.vsh", SCREEN_VERTEX);
        write(pack, "composite.fsh", """
                #version 120
                uniform sampler2D colortex0;
                uniform sampler2D depthtex0;
                varying vec2 position;
                void main() {
                /* DRAWBUFFERS:0 */
                    gl_FragData[0] = texture2D(colortex0, position) * texture2D(depthtex0, position).r;
                }
                """);
        write(pack, "final.vsh", SCREEN_VERTEX);
        write(pack, "final.fsh", """
                #version 120
                uniform sampler2D colortex0;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(colortex0, position);
                }
                """);
    }

    /** Records the steps the walk runs and lends the host targets of a frame. */
    static final class RunSteps implements AvelFrameExecutor.Listener {
        final List<Integer> ran = new ArrayList<>();
        private final Map<Boolean, ChaosGpuTexture> hostTextures = new HashMap<>();

        @Override
        public boolean beforeStep(int step) {
            this.ran.add(step);
            return true;
        }

        @Override
        public void afterStep(int step) {
        }

        boolean ranNode(AvelPlanInstance instance, String node) {
            for (int step : this.ran) {
                if (instance.plan().steps().get(step) instanceof AvelPlanStep.Run run && run.node().id().equals(node)) return true;
            }
            return false;
        }

        ChaosGpuTexture hostTexture(ChaosGpuExecutor executor, AvelPlanResource resource) {
            boolean isDepth = resource.definition() instanceof AvelGraphResource.Texture texture && texture.isDepth();
            return this.hostTextures.computeIfAbsent(isDepth, depth -> executor.createTexture2D(depth ? "host depth" : "host color", depth ? ChaosGpuTextureFormat.DEPTH32F : ChaosGpuTextureFormat.RGBA8, SIZE, SIZE, 1));
        }
    }

    /**
     * An executor whose every call succeeds and draws nothing: pipelines link at once, objects are stubs of their
     * interface, collections are empty and numbers are positive, so sizes, limits and counts stay valid.
     */
    static final class StubGpu implements InvocationHandler {
        final ChaosGpuExecutor executor = (ChaosGpuExecutor) stub(ChaosGpuExecutor.class, this);
        final List<ChaosGpuPipelineDescriptor> pipelines = new ArrayList<>();
        private final Map<Class<?>, Object> stubs = new HashMap<>();

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            if (arguments != null && arguments[0] instanceof ChaosGpuPipelineDescriptor pipeline) this.pipelines.add(pipeline);
            return switch (method.getName()) {
                case "name" -> "opengl";
                case "version" -> "4.6.0 stub";
                default -> this.value(proxy, method, arguments);
            };
        }

        private Object value(Object proxy, Method method, Object[] arguments) {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == arguments[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> "stub";
                };
            }
            if (method.isDefault()) {
                try {
                    return InvocationHandler.invokeDefault(proxy, method, arguments);
                } catch (Throwable exception) {
                    throw new IllegalStateException(exception);
                }
            }
            Class<?> type = method.getReturnType();
            if (type == void.class) return null;
            if (type == boolean.class) return !method.getName().equals("isCompute");
            if (type == int.class) return STUB_INT;
            if (type == long.class) return 1L;
            if (type == float.class) return 1.0f;
            if (type == double.class) return 1.0;
            if (type == String.class) return "stub";
            if (type.isArray()) return Array.newInstance(type.getComponentType(), 0);
            if (type.isEnum()) return type.getEnumConstants()[0];
            if (type == List.class || type == Collection.class || type == Iterable.class) return List.of();
            if (type == Set.class) return Set.of();
            if (type == Map.class) return Map.of();
            if (type == Optional.class) return Optional.empty();
            if (type == Iterator.class) return List.of().iterator();
            if (type.isInterface()) return this.stubs.computeIfAbsent(type, key -> stub(key, this));
            return null;
        }

        static Object stub(Class<?> type, InvocationHandler handler) {
            Class<?>[] interfaces = ChaosGpuResource.class.isAssignableFrom(type) ? new Class<?>[] {type} : new Class<?>[] {type, ChaosGpuResource.class};
            return Proxy.newProxyInstance(type.getClassLoader(), interfaces, handler);
        }
    }
}
