package dev.elifian.chaoslumen.common.pack.load;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LumenPackLoaderTest {
    @Test
    void discoverSortsIgnoringCase(@TempDir Path packs) throws IOException {
        Files.createDirectories(packs.resolve("beta/shaders"));
        Files.createDirectories(packs.resolve("Alpha/shaders"));
        Files.createDirectories(packs.resolve("notAPack"));
        assertEquals(List.of("Alpha", "beta"), LumenPackLoader.discover(packs));
    }
}
