package dev.elifian.avel.common.baseline.graph;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.baseline.AvelGraphBaselineBridge;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;

/** Parity of small in-memory packs, one feature each, so a difference names its cause. */
final class AvelSmallPackParityTest {
    private static final String VERTEX = "#version 330 compatibility\nout vec2 texcoord;\nvoid main() {\n    gl_Position = ftransform();\n    texcoord = gl_MultiTexCoord0.xy;\n}\n";

    /** Reference facts of each test's pack, recorded from the runtime classes the production facts replaced. */
    private static final Path REFERENCE_FOLDER = sourceTree().resolve("common/src/test/resources/dev/elifian/avel/common/baseline/graph/small-packs");

    @TempDir
    Path directory;
    private Path referenceFile;

    @BeforeEach
    void nameReference(TestInfo test) {
        this.referenceFile = REFERENCE_FOLDER.resolve(test.getTestMethod().orElseThrow().getName() + ".txt");
    }

    /** Tests run in a build folder of a version project; the facts live in the shared source tree above it. */
    private static Path sourceTree() {
        Path workingFolder = Path.of("").toAbsolutePath();
        for (Path folder = workingFolder; folder != null; folder = folder.getParent()) {
            if (Files.isDirectory(folder.resolve("common/src/test/resources"))) return folder;
        }
        throw new IllegalStateException("no Avel source tree above " + workingFolder);
    }

    private static String fragment(String declarations, String drawBuffers, String body) {
        return "#version 330 compatibility\n" + declarations + "in vec2 texcoord;\n/* DRAWBUFFERS:" + drawBuffers + " */\nvoid main() {\n" + body + "\n}\n";
    }

    private static String copyColor(String source, String drawBuffers) {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < drawBuffers.length(); i++) body.append("    gl_FragData[").append(i).append("] = texture(colortex").append(source).append(", texcoord);\n");
        return fragment("uniform sampler2D colortex" + source + ";\n", drawBuffers, body.toString());
    }

    private static String compute(String declarations, String body) {
        return "#version 430 compatibility\nlayout(local_size_x = 16, local_size_y = 16) in;\n" + declarations + "void main() {\n" + body + "\n}\n";
    }

    private static Map<String, String> pass(String stem, String drawBuffers, String source) {
        Map<String, String> files = new LinkedHashMap<>();
        files.put(stem + ".vsh", VERTEX);
        files.put(stem + ".fsh", copyColor(source, drawBuffers));
        return files;
    }

    private Map<String, String> chain() {
        Map<String, String> files = pass("composite", "01", "0");
        files.putAll(pass("composite1", "0", "1"));
        files.putAll(pass("final", "0", "0"));
        files.put("shaders.properties", "");
        return files;
    }

    @Test
    void compositeChainWithFinal() throws Exception {
        check(chain());
    }

    @Test
    void noFinalProgram() throws Exception {
        Map<String, String> files = chain();
        files.remove("final.vsh");
        files.remove("final.fsh");
        check(files);
    }

    @Test
    void explicitAndDisabledFlips() throws Exception {
        Map<String, String> files = chain();
        files.put("shaders.properties", "flip.composite.colortex0=false\nflip.composite1.colortex1=true\n");
        check(files);
    }

    @Test
    void preFlips() throws Exception {
        Map<String, String> files = chain();
        files.put("shaders.properties", "flip.composite_pre.colortex1=true\nflip.prepare_pre.colortex0=true\n");
        files.putAll(pass("prepare", "0", "0"));
        check(files);
    }

    @Test
    void scaledPassAndPerBufferBlend() throws Exception {
        Map<String, String> files = chain();
        files.put("shaders.properties", "scale.composite1=0.5 0.25 0.25\nblend.composite.colortex1=SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ZERO\nblend.composite1=ONE ONE ONE ONE\n");
        check(files);
    }

    @Test
    void computeChainBeforeAndAfterAFullscreenPass() throws Exception {
        Map<String, String> files = chain();
        files.put("composite.csh", compute("uniform sampler2D colortex0;\n", ""));
        files.put("composite1_a.csh", compute("uniform sampler2D colortex1;\n", ""));
        files.put("composite1.csh", compute("", ""));
        files.put("final.csh", compute("uniform sampler2D colortex0;\n", ""));
        check(files);
    }

    @Test
    void indirectDispatchAndFixedGroups() throws Exception {
        Map<String, String> files = chain();
        files.put("composite.csh", compute("layout(std430, binding = 0) buffer Args {\n    uint count[];\n};\n", "    count[0] = 1u;"));
        files.put("composite1.csh", compute("", "").replace("local_size_x = 16", "local_size_x = 8"));
        files.put("shaders.properties", "bufferObject.0=1024\nindirect.composite=0 0\n");
        check(files);
    }

    @Test
    void mipmappedBuffer() throws Exception {
        Map<String, String> files = chain();
        files.put("composite1.fsh", fragment("uniform sampler2D colortex1;\nconst bool colortex1MipmapEnabled = true;\n", "0", "    gl_FragData[0] = texture(colortex1, texcoord);"));
        check(files);
    }

    @Test
    void clearControlsOfBuffers() throws Exception {
        Map<String, String> files = chain();
        files.put("composite.fsh", copyColor("0", "01").replace("void main", "const bool colortex1Clear = false;\nconst vec4 colortex0ClearColor = vec4(0.5, 0.5, 0.5, 1.0);\nvoid main"));
        check(files);
    }

    @Test
    void packWithShadowPassAndShadowComposite() throws Exception {
        Map<String, String> files = chain();
        files.put("shadow.vsh", VERTEX);
        files.put("shadow.fsh", fragment("uniform sampler2D tex;\n", "0", "    gl_FragData[0] = vec4(1.0);"));
        files.put("composite.fsh", fragment("uniform sampler2D colortex0;\nuniform sampler2D shadowtex0;\nuniform sampler2D shadowcolor0;\n", "01", "    gl_FragData[0] = texture(colortex0, texcoord) * texture(shadowtex0, texcoord).r * texture(shadowcolor0, texcoord);\n    gl_FragData[1] = vec4(1.0);"));
        files.putAll(pass("shadowcomp", "0", "0"));
        files.put("shadowcomp.fsh", fragment("uniform sampler2D shadowcolor0;\n", "0", "    gl_FragData[0] = texture(shadowcolor0, texcoord);"));
        check(files);
    }

    @Test
    void sceneProgramsReadingDepthAndWriteSeveralBuffers() throws Exception {
        Map<String, String> files = chain();
        files.put("gbuffers_terrain.vsh", VERTEX);
        files.put("gbuffers_terrain.fsh", fragment("uniform sampler2D colortex2;\n", "012", "    gl_FragData[0] = vec4(1.0);\n    gl_FragData[1] = texture(colortex2, texcoord);\n    gl_FragData[2] = vec4(0.0);"));
        files.put("gbuffers_water.vsh", VERTEX);
        files.put("gbuffers_water.fsh", fragment("", "03", "    gl_FragData[0] = vec4(1.0);\n    gl_FragData[1] = vec4(0.0);"));
        files.put("deferred.vsh", VERTEX);
        files.put("deferred.fsh", fragment("uniform sampler2D colortex0;\nuniform sampler2D depthtex1;\nuniform sampler2D depthtex2;\n", "0", "    gl_FragData[0] = texture(colortex0, texcoord) * texture(depthtex1, texcoord) * texture(depthtex2, texcoord);"));
        check(files);
    }

    @Test
    void halvedDispatchIsReported() throws Exception {
        Map<String, String> files = chain();
        files.put("composite.csh", compute("uniform sampler2D colortex0;\n", ""));
        checkMutated(files, AvelPipelineMutations::halveDispatchOf);
    }

    @Test
    void removedStorageAccessIsReported() throws Exception {
        Map<String, String> files = chain();
        files.put("composite.csh", compute("layout(std430, binding = 0) buffer Args {\n    uint count[];\n};\n", "    count[0] = 1u;"));
        files.put("shaders.properties", "bufferObject.0=1024\n");
        checkMutated(files, AvelPipelineMutations::removeStorageAccessOf);
    }

    private void checkMutated(Map<String, String> files, UnaryOperator<AvelGraphPipeline> mutation) throws Exception {
        AvelGraphBaselineBridge.LoadedPack loaded = AvelGraphBaselineBridge.load(write(files), null);
        AvelParity.Result result = AvelParity.run(loaded.pack(), loaded.gbuffer(), loaded.maxGlslVersion(), AvelDimension.ROOT, this.referenceFile, mutation);
        assertTrue(!result.differences().isEmpty(), "the comparison did not see the mutation");
    }

    private void check(Map<String, String> files) throws Exception {
        Path pack = write(files);
        AvelGraphBaselineBridge.LoadedPack loaded = AvelGraphBaselineBridge.load(pack, null);
        AvelParity.Result result = AvelParity.run(loaded.pack(), loaded.gbuffer(), loaded.maxGlslVersion(), AvelDimension.ROOT, this.referenceFile);
        assertTrue(result.events() > 0, "the reference frame produced no events: " + result.differences());
        assertTrue(result.differences().isEmpty(), String.join("\n", result.differences()));
    }

    private Path write(Map<String, String> files) throws IOException {
        Path root = Files.createTempDirectory(this.directory, "pack");
        Path shaders = root.resolve("shaders");
        Files.createDirectories(shaders);
        for (Map.Entry<String, String> file : files.entrySet()) Files.writeString(shaders.resolve(file.getKey()), file.getValue());
        return root;
    }
}
