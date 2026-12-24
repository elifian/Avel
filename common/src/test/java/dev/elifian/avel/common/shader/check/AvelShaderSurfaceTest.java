package dev.elifian.avel.common.shader.check;

import static dev.elifian.avel.common.shader.check.AvelShaderTesting.clean;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.describe;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.problems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceChannel;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceField;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import java.util.List;
import org.junit.jupiter.api.Test;

class AvelShaderSurfaceTest {
    private static final String FIELDS = "color, gamma_color, albedo, normal, lightmap, material, emission and specular";

    private static List<SurfaceChannel> surfaceOf(String declaration, String name) {
        AvelShaderModule module = clean(declaration);
        for (Resource resource : module.resources()) {
            if (resource.id().name().equals(name)) return resource.surface();
        }
        throw new AssertionError("no target " + name);
    }

    @Test
    void everyFieldIsParsedWithItsDefaultOrNamedComponents() {
        assertEquals(List.of(new SurfaceChannel(SurfaceField.COLOR, "rgba")), surfaceOf("target a : RGBA16F surface(color);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.GAMMA_COLOR, "rgb")), surfaceOf("target a : RGB8 surface(gamma_color);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.ALBEDO, "gba")), surfaceOf("target a : RGBA8 surface(albedo: gba);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.NORMAL, "rgb")), surfaceOf("target a : RGBA16 surface(normal);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.LIGHTMAP, "rg"), new SurfaceChannel(SurfaceField.MATERIAL, "b")), surfaceOf("target a : RGBA8 surface(lightmap: rg, material: b);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.EMISSION, "a")), surfaceOf("target a : RGBA8 surface(emission:a);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.SPECULAR, "rgba")), surfaceOf("target a : RGBA8 surface(specular);", "a"));
        assertEquals(List.of(new SurfaceChannel(SurfaceField.SPECULAR, "r")), surfaceOf("target a : R8 surface(specular);", "a"));
        assertEquals(List.of(), surfaceOf("target a : RGBA8;", "a"));
    }

    @Test
    void componentsMustExistInTheFormatAndFitTheField() {
        assertEquals(List.of(
                "1: unknown surface field gloss; fields are " + FIELDS,
                "2: surface field lightmap names component b, but format RG8 of target b has only rg",
                "3: surface field color names component a, but format RGB8 of target c has only rgb",
                "4: surface field normal takes 3 component(s), not 2",
                "5: components rr of surface field lightmap must be distinct letters of rgba",
                "6: components x of surface field material must be distinct letters of rgba",
                "7: surface field color takes 3 to 4 component(s), not 2",
                "8: surface fields normal and material both store component b of target h",
                "9: surface(...) on target i names no field; fields are " + FIELDS), problems("""
                target a : RGBA8 surface(gloss);
                target b : RG8 surface(lightmap: rb);
                target c : RGB8 surface(color: rgba);
                target d : RGBA8 surface(normal: rg);
                target e : RGBA8 surface(lightmap: rr);
                target f : RGBA8 surface(material: x);
                target g : RGBA8 surface(color: rg);
                target h : RGBA8 surface(normal, material: b);
                target i : RGBA8 surface();
                """));
    }

    @Test
    void integerAndShadowTargetsHoldNoSurface() {
        assertEquals(List.of(
                "1: target a has the integer format RGBA8UI and cannot hold surface(...); a surface is stored in float or normalized components",
                "2: target b has the integer format R32I and cannot hold surface(...); a surface is stored in float or normalized components",
                "3: shadow target c holds the shadow map and takes no surface(...)"), problems("""
                target a : RGBA8UI surface(color);
                target b : R32I surface(material);
                target c : RGBA8 shadow surface(color);
                """));
    }

    @Test
    void aTargetTakesOneSurfaceAttribute() {
        assertEquals(List.of("1: target a already has surface"), problems("target a : RGBA8 surface(color) surface(normal);"));
    }

    @Test
    void aFieldAndTheColourHaveOneTargetAcrossModules() {
        AvelShaderSession.Result result = new AvelShaderTesting()
                .file("lib/gbuffer.avsl", "target libColor : RGBA16F surface(color);\ntarget libNormal : RGBA16 surface(normal);\n")
                .file("main.avsl", "import \"lib/gbuffer.avsl\" as gbuffer;\ntarget mainColor : RGBA16F surface(gamma_color);\ntarget mainNormal : RGBA16 surface(normal);\ntarget lightTarget : RGBA8 surface(lightmap);\ntarget twinTarget : RGBA8 surface(lightmap);\n")
                .check("main.avsl");
        assertEquals(List.of(
                "2: target mainColor holds the colour as gamma_color, but target libColor in lib/gbuffer.avsl already holds it as color",
                "3: surface field normal of target mainNormal is already stored by target libNormal in lib/gbuffer.avsl",
                "5: surface field lightmap of target twinTarget is already stored by target lightTarget in main.avsl"), describe(result.problems()));
    }

    @Test
    void exportsOfATargetChangeWithItsSurface() {
        String plain = new AvelShaderTesting().file("main.avsl", "target a : RGBA8;\n").check("main.avsl").exports().get("main.avsl").hash();
        String colour = new AvelShaderTesting().file("main.avsl", "target a : RGBA8 surface(color);\n").check("main.avsl").exports().get("main.avsl").hash();
        String albedo = new AvelShaderTesting().file("main.avsl", "target a : RGBA8 surface(albedo);\n").check("main.avsl").exports().get("main.avsl").hash();
        assertNotEquals(plain, colour);
        assertNotEquals(colour, albedo);
    }
}
