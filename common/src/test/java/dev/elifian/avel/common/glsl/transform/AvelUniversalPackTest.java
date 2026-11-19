package dev.elifian.avel.common.glsl.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelUniversalPackTest {
    private static final String VERTEX = "#version 120\nvoid main() {\n    gl_Position = ftransform();\n}\n";
    private static final String FRAGMENT = "#version 120\nvoid main() {\n    gl_FragData[0] = vec4(1.0);\n}\n";

    @TempDir
    Path root;

    @Test
    void basicProgramFallback() throws Exception {
        write("gbuffers_basic");
        AvelPack pack = load();
        AvelDimension overworld = pack.dimensionFor("minecraft:overworld");
        assertEquals(List.of(AvelDimension.ROOT), pack.dimensions());
        assertEquals(AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC), pack.resolve(overworld, AvelProgramKind.GBUFFERS_TERRAIN).id());
        assertNull(pack.resolve(overworld, AvelProgramKind.SHADOW));
    }

    @Test
    void moddedDimensions() throws Exception {
        write("gbuffers_basic");
        write("moon/gbuffers_textured");
        Files.writeString(this.root.resolve("shaders/dimension.properties"), "dimension.moon = othermod:moon othermod:asteroids\n");
        AvelPack pack = load();
        assertEquals(new AvelDimension("moon"), pack.dimensionFor("othermod:asteroids"));
        assertEquals(AvelProgramId.of(AvelProgramKind.GBUFFERS_TEXTURED), pack.resolve(pack.dimensionFor("othermod:moon"), AvelProgramKind.GBUFFERS_TERRAIN).id());
        assertEquals(AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC), pack.resolve(pack.dimensionFor("minecraft:overworld"), AvelProgramKind.GBUFFERS_TERRAIN).id());
    }

    @Test
    void wildcardDimension() throws Exception {
        write("gbuffers_basic");
        write("moon/gbuffers_textured");
        Files.writeString(this.root.resolve("shaders/dimension.properties"), "dimension.moon = *\n");
        assertEquals(new AvelDimension("moon"), load().dimensionFor("minecraft:the_nether"));
    }

    private void write(String stem) throws IOException {
        Path vertex = this.root.resolve("shaders").resolve(stem + ".vsh");
        Files.createDirectories(vertex.getParent());
        Files.writeString(vertex, VERTEX);
        Files.writeString(this.root.resolve("shaders").resolve(stem + ".fsh"), FRAGMENT);
    }

    private AvelPack load() throws Exception {
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            return AvelPackLoader.load(source, Map.of(), null);
        }
    }
}
