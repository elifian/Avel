package dev.elifian.avel.common.pack.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.baseline.graph.AvelStubExecutor;
import dev.elifian.avel.common.glsl.program.AvelAddonPrograms;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Far classes of an Iris pack: a node each for the addon programs of a registered source the pack has, none for addon
 * files no source registered, and one program per base kind, so a second source falls back to terrain.
 */
final class AvelIrisFarGeometryTest {
    private static final int MAX_GLSL_VERSION = 460;
    /** Second source's programs; the pack has only its opaque one, which loses the far class to the first by name. */
    private static final String LOD_TERRAIN = "lod_terrain";
    private static final String LOD_WATER = "lod_water";
    private static final String UNREGISTERED_TERRAIN = "unregistered_terrain";
    private static final String VERTEX = """
            #version 120
            varying vec2 texcoord;
            void main() {
                gl_Position = ftransform();
                texcoord = gl_MultiTexCoord0.xy;
            }
            """;

    @TempDir
    Path directory;

    @BeforeAll
    static void registerSources() {
        AvelAddonPrograms.register(AvelDistantHorizonsPrograms.TERRAIN, AvelProgramKind.GBUFFERS_TERRAIN, "dhProjection");
        AvelAddonPrograms.register(AvelDistantHorizonsPrograms.WATER, AvelProgramKind.GBUFFERS_WATER, "dhProjection");
        AvelAddonPrograms.register(AvelDistantHorizonsPrograms.SHADOW, AvelProgramKind.SHADOW_SOLID, null);
        AvelAddonPrograms.register(LOD_TERRAIN, AvelProgramKind.GBUFFERS_TERRAIN, "lodProjection");
        AvelAddonPrograms.register(LOD_WATER, AvelProgramKind.GBUFFERS_WATER, "lodProjection");
    }

    @Test
    void registeredSourceProgramsGetFarDraws() throws Exception {
        writeBasePack();
        program(AvelDistantHorizonsPrograms.TERRAIN, "02");
        program(AvelDistantHorizonsPrograms.WATER, "3");
        program(AvelDistantHorizonsPrograms.SHADOW, "0");
        program(LOD_TERRAIN, "1");
        AvelIrisGraph graph = importPack();
        List<AvelGraphNode> nodes = graph.pipeline().nodes();

        AvelGraphNode farTerrain = node(nodes, "gbuffers:far_terrain");
        assertDraws(farTerrain, AvelGraphGeometry.FAR_TERRAIN, AvelDistantHorizonsPrograms.TERRAIN);
        assertTrue(farTerrain.accesses().contains(AvelGraphAccess.color("colortex0")) && farTerrain.accesses().contains(AvelGraphAccess.color("colortex2")), "far terrain targets: " + farTerrain.accesses());
        assertFalse(farTerrain.accesses().contains(AvelGraphAccess.color("colortex1")), "far terrain took the second source's targets: " + farTerrain.accesses());
        AvelGraphNode farWater = node(nodes, "gbuffers:far_water");
        assertDraws(farWater, AvelGraphGeometry.FAR_WATER, AvelDistantHorizonsPrograms.WATER);
        assertTrue(farWater.accesses().contains(AvelGraphAccess.color("colortex3")), "far water targets: " + farWater.accesses());

        List<String> ids = nodes.stream().map(AvelGraphNode::id).toList();
        assertTrue(ids.indexOf("gbuffers:celestial") < ids.indexOf("gbuffers:far_terrain") && ids.indexOf("gbuffers:far_terrain") < ids.indexOf("gbuffers:terrain_solid"), "far terrain out of host order: " + ids);
        assertTrue(ids.indexOf("gbuffers:translucent_entities") < ids.indexOf("gbuffers:far_water") && ids.indexOf("gbuffers:far_water") < ids.indexOf("gbuffers:terrain_translucent"), "far water out of host order: " + ids);

        AvelGraphWork.SceneDraw opaqueCasters = (AvelGraphWork.SceneDraw) node(nodes, "shadow:opaque").work();
        assertEquals(AvelDistantHorizonsPrograms.SHADOW, opaqueCasters.shaders().get(AvelGraphGeometry.FAR_TERRAIN).program());
        assertEquals("shadow", opaqueCasters.shaders().get(AvelGraphGeometry.TERRAIN_SOLID).program());
        assertTrue(opaqueCasters.filter().geometry().contains(AvelGraphGeometry.FAR_TERRAIN));

        assertEquals(Set.of(AvelDistantHorizonsPrograms.TERRAIN, AvelDistantHorizonsPrograms.WATER, AvelDistantHorizonsPrograms.SHADOW), graph.farPrograms(), "far programs the runtime lets draw in the far classes");
        AvelGraphCompiler.compile(graph.pipeline(), "");
    }

    @Test
    void unregisteredAddonFilesGetNoFarDraws() throws Exception {
        writeBasePack();
        program(UNREGISTERED_TERRAIN, "02");
        AvelIrisGraph graph = importPack();
        for (AvelGraphNode node : graph.pipeline().nodes()) {
            if (!(node.work() instanceof AvelGraphWork.SceneDraw draw)) continue;
            assertTrue(draw.filter().geometry().stream().noneMatch(AvelGraphGeometry::isFar), node.id() + " draws a far class");
            assertNull(draw.shaders().get(AvelGraphGeometry.FAR_TERRAIN), node.id());
        }
        assertTrue(graph.farPrograms().isEmpty(), "far programs: " + graph.farPrograms());
    }

    @Test
    void sourceWithoutPackProgramKeepsTerrain() throws Exception {
        writeBasePack();
        program(LOD_TERRAIN, "1");
        AvelIrisGraph graph = importPack();
        assertDraws(node(graph.pipeline().nodes(), "gbuffers:far_terrain"), AvelGraphGeometry.FAR_TERRAIN, LOD_TERRAIN);
        assertTrue(graph.pipeline().nodes().stream().noneMatch(node -> node.id().equals("gbuffers:far_water")), "far water without a pack program");
        // The runtime draws a layer in its far class only for a program listed here, so lod_water batches stay on gbuffers_water.
        assertEquals(Set.of(LOD_TERRAIN), graph.farPrograms());
    }

    private static void assertDraws(AvelGraphNode node, AvelGraphGeometry geometry, String program) {
        AvelGraphWork.SceneDraw draw = (AvelGraphWork.SceneDraw) node.work();
        assertEquals(Set.of(geometry), draw.filter().geometry(), node.id());
        assertEquals(program, draw.defaultShader().program(), node.id());
    }

    private static AvelGraphNode node(List<AvelGraphNode> nodes, String id) {
        return nodes.stream().filter(node -> node.id().equals(id)).findFirst().orElseThrow(() -> new AssertionError("no node " + id + " in " + nodes.stream().map(AvelGraphNode::id).toList()));
    }

    private AvelIrisGraph importPack() throws Exception {
        AvelPack pack;
        try (AvelPackSource source = AvelPackLoader.open(this.directory)) {
            pack = AvelPackLoader.load(source, Map.of(), null);
        }
        return AvelIrisGraphImporter.importPack(pack, AvelDimension.OVERWORLD, AvelStubExecutor.irisFacts(pack, AvelGbufferLayout.defaults(), MAX_GLSL_VERSION));
    }

    private void writeBasePack() throws IOException {
        program("gbuffers_terrain", "0");
        program("gbuffers_water", "0");
        program("shadow", "0");
        write("composite.vsh", VERTEX);
        write("composite.fsh", """
                #version 120
                uniform sampler2D colortex0;
                varying vec2 texcoord;
                void main() {
                /* DRAWBUFFERS:0 */
                    gl_FragData[0] = texture2D(colortex0, texcoord);
                }
                """);
    }

    /** Scene program writing each listed color buffer from the block atlas. */
    private void program(String stem, String drawBuffers) throws IOException {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < drawBuffers.length(); i++) body.append("    gl_FragData[").append(i).append("] = texture2D(texture, texcoord);\n");
        write(stem + ".vsh", VERTEX);
        write(stem + ".fsh", "#version 120\nuniform sampler2D texture;\nvarying vec2 texcoord;\nvoid main() {\n/* DRAWBUFFERS:" + drawBuffers + " */\n" + body + "}\n");
    }

    private void write(String path, String text) throws IOException {
        Path file = this.directory.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
