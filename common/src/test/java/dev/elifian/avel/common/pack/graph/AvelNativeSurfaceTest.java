package dev.elifian.avel.common.pack.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AvelNativeSurfaceTest {
    private static AvelNativeSurface of(String source) {
        Map<String, String> files = new HashMap<>();
        files.put("main.avsl", source);
        AvelShaderSession.Result result = new AvelShaderSession(files::get, List.of()).check("main.avsl");
        assertTrue(result.isClean(), result.problems().toString());
        return AvelNativeSurface.of(result.modules().values());
    }

    @Test
    void colourTargetIsColorTargetZeroAndTheRestFollowInOrder() {
        AvelNativeSurface surface = of("""
                target lightTex : RGBA8 surface(lightmap: rg, material: b);
                target normalTex : RGBA16 surface(normal);
                target sceneTex : RGBA16F surface(color);
                target plainTex : RGBA8;
                """);
        assertEquals(List.of(new SymbolId("main.avsl", "sceneTex"), new SymbolId("main.avsl", "lightTex"), new SymbolId("main.avsl", "normalTex")), surface.targets());
        AvelGbufferLayout layout = surface.layout();
        assertEquals("avel", layout.origin());
        assertTrue(layout.isForwardLit());
        assertTrue(layout.isLinear());
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.ALBEDO, 0, "rgba", AvelSurfaceEncoding.RAW, false), layout.channel(AvelSurfaceField.ALBEDO));
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.LIGHTMAP, 1, "rg", AvelSurfaceEncoding.RAW, false), layout.channel(AvelSurfaceField.LIGHTMAP));
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.MATERIAL_ID, 1, "b", AvelSurfaceEncoding.UNORM8_ID, false), layout.channel(AvelSurfaceField.MATERIAL_ID));
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.NORMAL, 2, "rgb", AvelSurfaceEncoding.SIGNED_UNORM, false), layout.channel(AvelSurfaceField.NORMAL));
        assertEquals(new SymbolId("main.avsl", "normalTex"), surface.targetOf(2));
        assertNull(surface.targetOf(3));
    }

    @Test
    void materialIdIsRawInFloatFormats() {
        AvelNativeSurface surface = of("target a : RGBA16F surface(gamma_color: rgb, material: a);");
        assertEquals(AvelSurfaceEncoding.RAW, surface.layout().channel(AvelSurfaceField.MATERIAL_ID).encoding());
        assertEquals(0, surface.layout().channel(AvelSurfaceField.MATERIAL_ID).colorTarget());
        assertFalse(surface.layout().isLinear());
    }

    @Test
    void albedoMakesThePackDeferred() {
        AvelNativeSurface surface = of("target a : RGBA8 surface(albedo);");
        assertFalse(surface.layout().isForwardLit());
        assertFalse(surface.layout().isLinear());
    }

    @Test
    void withoutAColourTargetSlotZeroIsEmpty() {
        AvelNativeSurface surface = of("target a : RGBA16 surface(normal);");
        assertNull(surface.targetOf(0));
        assertEquals(1, surface.layout().channel(AvelSurfaceField.NORMAL).colorTarget());
        assertEquals(new SymbolId("main.avsl", "a"), surface.targetOf(1));
    }
}
