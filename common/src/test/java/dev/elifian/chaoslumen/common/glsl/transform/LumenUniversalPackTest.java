package dev.elifian.chaoslumen.common.glsl.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoader;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LumenUniversalPackTest {
    private static final String VERTEX = "#version 120\nvoid main() {\n    gl_Position = ftransform();\n}\n";
    private static final String FRAGMENT = "#version 120\nvoid main() {\n    gl_FragData[0] = vec4(1.0);\n}\n";

    @TempDir
    Path root;

    @Test
    void basicProgramFallback() throws Exception {
        write("gbuffers_basic");
        LumenPack pack = load();
        LumenDimension overworld = pack.dimensionFor("minecraft:overworld");
        assertEquals(List.of(LumenDimension.ROOT), pack.dimensions());
        assertEquals(LumenProgramId.of(LumenProgramKind.GBUFFERS_BASIC), pack.resolve(overworld, LumenProgramKind.GBUFFERS_TERRAIN).id());
        assertNull(pack.resolve(overworld, LumenProgramKind.SHADOW));
    }

    @Test
    void moddedDimensions() throws Exception {
        write("gbuffers_basic");
        write("moon/gbuffers_textured");
        Files.writeString(this.root.resolve("shaders/dimension.properties"), "dimension.moon = othermod:moon othermod:asteroids\n");
        LumenPack pack = load();
        assertEquals(new LumenDimension("moon"), pack.dimensionFor("othermod:asteroids"));
        assertEquals(LumenProgramId.of(LumenProgramKind.GBUFFERS_TEXTURED), pack.resolve(pack.dimensionFor("othermod:moon"), LumenProgramKind.GBUFFERS_TERRAIN).id());
        assertEquals(LumenProgramId.of(LumenProgramKind.GBUFFERS_BASIC), pack.resolve(pack.dimensionFor("minecraft:overworld"), LumenProgramKind.GBUFFERS_TERRAIN).id());
    }

    @Test
    void wildcardDimension() throws Exception {
        write("gbuffers_basic");
        write("moon/gbuffers_textured");
        Files.writeString(this.root.resolve("shaders/dimension.properties"), "dimension.moon = *\n");
        assertEquals(new LumenDimension("moon"), load().dimensionFor("minecraft:the_nether"));
    }

    private void write(String stem) throws IOException {
        Path vertex = this.root.resolve("shaders").resolve(stem + ".vsh");
        Files.createDirectories(vertex.getParent());
        Files.writeString(vertex, VERTEX);
        Files.writeString(this.root.resolve("shaders").resolve(stem + ".fsh"), FRAGMENT);
    }

    private LumenPack load() throws Exception {
        try (LumenPackSource source = LumenPackLoader.open(this.root)) {
            return LumenPackLoader.load(source, Map.of(), null);
        }
    }
}
