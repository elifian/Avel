package dev.elifian.avel.common.pack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class AvelPackKeyTest {
    @Test
    void dropsExtensionAndVersion() {
        assertEquals("complementaryreimagined", AvelPackKey.of("ComplementaryReimagined_r5.8.1.zip"));
        assertEquals("bsl", AvelPackKey.of("BSL_v8.2.09.zip"));
        assertEquals("makeup-ultrafast", AvelPackKey.of("MakeUp-UltraFast-9.4c.zip"));
    }

    @Test
    void foldersHaveNoExtension() {
        assertEquals("complementaryunbound", AvelPackKey.of("ComplementaryUnbound_r5.8.1"));
    }

    @Test
    void spacesBecomeUnderscores() {
        assertEquals("sildurs_vibrant_shaders", AvelPackKey.of("Sildurs Vibrant Shaders v1.50 Lite.zip"));
        assertEquals("seus_ptgi", AvelPackKey.of("SEUS PTGI.zip"));
    }

    @Test
    void versionOnlyNameStays() {
        assertEquals("_r1", AvelPackKey.of("_r1.zip"));
        assertEquals("", AvelPackKey.version("_r1.zip"));
    }

    @Test
    void versionAfterSeparator() {
        assertEquals("r5.8.1", AvelPackKey.version("ComplementaryReimagined_r5.8.1.zip"));
        assertEquals("9.4c", AvelPackKey.version("MakeUp-UltraFast-9.4c.zip"));
        assertEquals("", AvelPackKey.version("SEUS PTGI.zip"));
    }
}
