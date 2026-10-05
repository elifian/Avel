package dev.elifian.chaoslumen.common.pack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class LumenPackKeyTest {
    @Test
    void dropsExtensionAndVersion() {
        assertEquals("complementaryreimagined", LumenPackKey.of("ComplementaryReimagined_r5.8.1.zip"));
        assertEquals("bsl", LumenPackKey.of("BSL_v8.2.09.zip"));
        assertEquals("makeup-ultrafast", LumenPackKey.of("MakeUp-UltraFast-9.4c.zip"));
    }

    @Test
    void foldersHaveNoExtension() {
        assertEquals("complementaryunbound", LumenPackKey.of("ComplementaryUnbound_r5.8.1"));
    }

    @Test
    void spacesBecomeUnderscores() {
        assertEquals("sildurs_vibrant_shaders", LumenPackKey.of("Sildurs Vibrant Shaders v1.50 Lite.zip"));
        assertEquals("seus_ptgi", LumenPackKey.of("SEUS PTGI.zip"));
    }

    @Test
    void versionOnlyNameStays() {
        assertEquals("_r1", LumenPackKey.of("_r1.zip"));
        assertEquals("", LumenPackKey.version("_r1.zip"));
    }

    @Test
    void versionAfterSeparator() {
        assertEquals("r5.8.1", LumenPackKey.version("ComplementaryReimagined_r5.8.1.zip"));
        assertEquals("9.4c", LumenPackKey.version("MakeUp-UltraFast-9.4c.zip"));
        assertEquals("", LumenPackKey.version("SEUS PTGI.zip"));
    }
}
