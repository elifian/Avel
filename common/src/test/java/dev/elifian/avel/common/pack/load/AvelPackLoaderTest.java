package dev.elifian.avel.common.pack.load;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelPackLoaderTest {
    @Test
    void discoverSortsIgnoringCase(@TempDir Path packs) throws IOException {
        Files.createDirectories(packs.resolve("beta/shaders"));
        Files.createDirectories(packs.resolve("Alpha/shaders"));
        Files.createDirectories(packs.resolve("notAPack"));
        assertEquals(List.of("Alpha", "beta"), AvelPackLoader.discover(packs));
    }

    @Test
    void packsWithTheManifestAtTheRootAreFound(@TempDir Path packs) throws IOException {
        Files.createDirectories(packs.resolve("folder"));
        Files.writeString(packs.resolve("folder/avel.json5"), "{}");
        writeZip(packs.resolve("zipped.zip"), "Wrapped/avel.json5", "Wrapped/lib/sky.avsl");
        Files.createDirectories(packs.resolve("notAPack"));
        Files.writeString(packs.resolve("notAPack/notes.json5"), "{}");
        assertEquals(List.of("folder", "zipped.zip"), AvelPackLoader.discover(packs));
    }

    @Test
    void rootLayoutFilesAreReadUnderShaders(@TempDir Path packs) throws Exception {
        Files.createDirectories(packs.resolve("folder/lib"));
        Files.writeString(packs.resolve("folder/avel.json5"), "{}");
        Files.writeString(packs.resolve("folder/lib/sky.avsl"), "sky");
        writeZip(packs.resolve("zipped.zip"), "Wrapped/avel.json5", "Wrapped/lib/sky.avsl");
        for (String pack : List.of("folder", "zipped.zip")) {
            try (AvelPackSource source = AvelPackLoader.open(packs.resolve(pack))) {
                assertEquals(List.of("shaders/lib/sky.avsl"), source.list("shaders/lib"));
                assertEquals("sky", source.read("shaders/lib/sky.avsl"));
                assertEquals(null, source.read("lib/sky.avsl"));
            }
        }
    }

    private static void writeZip(Path file, String... entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write((entry.endsWith(".json5") ? "{}" : "sky").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }
}
