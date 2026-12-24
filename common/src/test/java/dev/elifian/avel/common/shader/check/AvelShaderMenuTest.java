package dev.elifian.avel.common.shader.check;

import static dev.elifian.avel.common.shader.check.AvelShaderTesting.clean;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.describe;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.problems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.ir.AvelShaderIr;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerFill;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ScreenItem;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class AvelShaderMenuTest {
    private static final String ROLES = "shadows, shadow_resolution, shadow_distance, sun_path_rotation, ambient_occlusion, volumetric_light, bloom, depth_of_field, motion_blur, reflections, clouds, anti_aliasing";
    private static final String TEXT_KEYS = "option.X, option.X.comment, value.X.<value>, prefix.X, suffix.X, screen.S, screen.S.comment, profile.P, profile.P.comment and profile.comment";

    @Test
    void optionAttributesAreTyped() {
        AvelShaderModule module = clean("""
                option float GLOW = 0.5 values(0.25, 0.5) slider role(bloom);
                option int STEPS = 2 range(1, 3, 1);
                option bool SHADOWS = true;
                """);
        AvelShaderIr.Option glow = module.options().get(0);
        assertTrue(glow.isSlider());
        assertEquals("bloom", glow.role());
        assertEquals(1, glow.location().line());
        assertEquals(List.of(1.0, 2.0, 3.0), module.options().get(1).values().stream().map(Literal::value).toList());
        assertEquals(List.of(), module.options().get(2).values());
    }

    @Test
    void optionAttributesThatContradictTheOptionAreErrors() {
        List<String> problems = problems("""
                option int A = 3 values(1, 2, 4);
                option float B = 1.0 values(1.0) range(0.0, 2.0, 1.0);
                option int C = 1;
                option bool D = true values(true, false);
                option bool E = true slider;
                option int F = 1 values(1, 2) role(fog);
                option int G = 1 values(1, 2) tooltip(x);
                option int H = 1 values(1, 2) slider slider;
                option int I = 0 range(0, 5000, 1);
                option int J = 1 values(1, 1, 2);
                option int K = 1 range(0, 2, 0.5);
                option float L = 0.3 range(0.0, 1.0, 0.25);
                """);
        assertEquals(List.of(
                "1: the default 3 of option A is not one of its values",
                "2: option B takes values(...) or range(...), not both",
                "3: option C needs values(...) or range(minimum, maximum, step)",
                "4: bool option D is on or off and takes no values(...) or range(...)",
                "5: bool option E is a toggle and takes no slider",
                "6: role takes one of " + ROLES,
                "7: unknown option attribute tooltip; options take values, range, slider and role",
                "8: option H already has slider(...)",
                "9: range gives 5001 values; a menu takes at most 1000",
                "10: values lists 1 twice",
                "11: range of a whole-number option needs whole numbers",
                "12: the default 0.3 of option L is not one of its values"), problems);
    }

    @Test
    void anOptionNameIsUniqueAcrossTheModulesOfAPack() {
        AvelShaderSession.Result result = new AvelShaderTesting().file("options.avsl", "option bool SHADOWS = true;\n").file("main.avsl", """
                import "options.avsl" as options;
                option bool SHADOWS = false;
                """).check("main.avsl");
        assertEquals(1, result.problems().size(), () -> describe(result.problems()).toString());
        assertTrue(result.problems().get(0).message().startsWith("option SHADOWS is already declared in "), () -> describe(result.problems()).toString());
    }

    @Test
    void layerAttributesAreTyped() {
        AvelShaderModule module = clean("""
                layer plain color("#80102030");
                layer fade color("#102030", "#FF000000") place(overlay) blend(multiply) opacity(0.5) pages(main);
                layer picture texture("menu/bg.png") fit(cover);
                layer code blend(add) {
                    screen.color = vec4(1.0);
                }
                """);
        List<AvelShaderIr.Layer> layers = module.layers();
        assertEquals(new LayerFill.Gradient(0x80102030, 0x80102030), layers.get(0).fill());
        assertEquals(AvelShaderIr.LayerPlace.BACKGROUND, layers.get(0).place());
        assertEquals(List.of(), layers.get(0).pages());
        AvelShaderIr.Layer fade = layers.get(1);
        assertEquals(new LayerFill.Gradient(0xFF102030, 0xFF000000), fade.fill());
        assertEquals(AvelShaderIr.LayerPlace.OVERLAY, fade.place());
        assertEquals(AvelShaderIr.LayerBlend.MULTIPLY, fade.blend());
        assertEquals(0.5f, fade.opacity());
        assertEquals(List.of("main"), fade.pages());
        assertEquals(new LayerFill.Picture("menu/bg.png", AvelShaderIr.LayerFit.COVER), layers.get(2).fill());
        assertInstanceOf(LayerFill.Code.class, layers.get(3).fill());
        assertEquals(List.of("layer/code/fragment"), layers.get(3).entries());
        assertEquals(AvelShaderIr.LayerBlend.ADD, layers.get(3).blend());
    }

    @Test
    void layerAttributesThatContradictTheLayerAreErrors() {
        List<String> problems = problems("""
                layer a color("#80102030") texture("x.png");
                layer b;
                layer c color("red");
                layer d color("#000000") fit(tile);
                layer e color("#000000") place(top) blend(screen) opacity(2) glow(1);
                layer f color("#000000") pages(NOWHERE);
                layer g color("#000000") color("#111111");
                """);
        assertEquals(List.of(
                "1: layer a draws one thing: a { } body, color(...) or texture(...)",
                "2: layer b draws nothing; give it a { } body, color(...) or texture(...)",
                "3: color takes one colour, or a top and a bottom colour, each \"#RRGGBB\" or \"#AARRGGBB\"",
                "3: layer c draws nothing; give it a { } body, color(...) or texture(...)",
                "4: fit(...) is for texture layers; layer d has no texture(...)",
                "5: place takes background or overlay",
                "5: blend takes alpha, add or multiply",
                "5: opacity takes a number from 0 to 1",
                "5: unknown layer attribute glow; layers take color, texture, place, blend, fit, opacity and pages",
                "7: layer g already has color(...)",
                "6: layer f shows on page NOWHERE, which is not a screen"), problems);
    }

    @Test
    void menuJoinsScreensProfilesAndTextsOfEveryModule() {
        AvelShaderSession.Result result = new AvelShaderTesting().file("options.avsl", """
                option bool SHADOWS = true;
                option int QUALITY = 2 values(1, 2, 3);
                option float GLOW = 1.0 values(0.5, 1.0);
                """).file("main.avsl", """
                import "options.avsl";
                menu {
                    accent = "#9FD8FF";
                    row = "#80000000";
                }
                profile LOW {
                    SHADOWS = false;
                    QUALITY = 1;
                }
                profile HIGH : LOW {
                    QUALITY = 3;
                    GLOW = 0.5;
                }
                screen main columns(1) { profile, empty, SHADOWS, DETAILS, }
                screen DETAILS { QUALITY, others }
                text en_us {
                    option.SHADOWS = "Shadows";
                    value.QUALITY.3 = "Best";
                    value.GLOW.0.5 = "Dim";
                    screen.DETAILS = "Details";
                    profile.HIGH.comment = "Everything on";
                    profile.comment = "Preset";
                }
                """).check("main.avsl");
        assertTrue(result.isClean(), () -> describe(result.problems()).toString());
        assertEquals(List.of(), result.warnings());
        Menu menu = result.menu();
        assertEquals(Map.of("accent", 0xFF9FD8FF, "row", 0x80000000), menu.colors());
        AvelShaderIr.Screen main = menu.screens().get(0);
        assertEquals(OptionalInt.of(1), main.columns());
        assertEquals(List.of(ScreenItem.ProfileSwitch.class, ScreenItem.Gap.class, ScreenItem.OptionRow.class, ScreenItem.Link.class), main.items().stream().map(Object::getClass).toList());
        assertEquals(new SymbolId("options.avsl", "SHADOWS"), ((ScreenItem.OptionRow) main.items().get(2)).option());
        assertEquals("DETAILS", ((ScreenItem.Link) main.items().get(3)).screen());
        assertEquals(OptionalInt.empty(), menu.screens().get(1).columns());
        List<String> high = new ArrayList<>();
        for (Map.Entry<SymbolId, Literal> value : menu.values(menu.profile("HIGH")).entrySet()) high.add(value.getKey().name() + "=" + value.getValue().value());
        assertEquals(List.of("QUALITY=3.0", "GLOW=0.5", "SHADOWS=0.0"), high);
        assertEquals(List.of("option.SHADOWS", "value.QUALITY.3", "value.GLOW.0.5", "screen.DETAILS", "profile.HIGH.comment", "profile.comment"), menu.texts().stream().map(AvelShaderIr.Text::key).toList());
        assertEquals("Dim", menu.texts().get(2).text());
        assertEquals("en_us", menu.texts().get(2).language());
    }

    @Test
    void menuNamesThatDoNotResolveAreErrors() {
        List<String> problems = problems("""
                option bool SHADOWS = true role(shadows);
                option int QUALITY = 2 values(1, 2, 3) role(shadows);
                option float LOST = 1.0 values(1.0);
                menu { accent = "blue"; glow = "#000000"; }
                profile LOW : NONE { SHADOWS = maybe; QUALITY = 5; FOG = 1; }
                profile A : B { }
                profile B : A { }
                screen options { SHADOWS, SHADOWS, NOWHERE }
                screen ORPHAN columns(0) { QUALITY }
                text english { option.FOG = "Fog"; value.QUALITY.7 = "Seven"; screen.NOWHERE = "x"; profile.LOW = "Low"; title = "x"; }
                text en_us { profile.LOW = "Low"; profile.LOW = "Again"; }
                """);
        assertEquals(List.of(
                "4: menu colour accent takes \"#RRGGBB\" or \"#AARRGGBB\", not \"blue\"",
                "4: unknown menu colour glow; the menu takes accent, accentLight, accentDark, text, muted, error, row, header, hover, highlight, focus, title, tooltip, scrollTrack, scrollThumb",
                "5: 'maybe' is not a bool",
                "5: profile LOW sets QUALITY to 5, which is not one of its values",
                "5: profile LOW sets FOG, which is not an option",
                "8: screen options places SHADOWS twice",
                "9: columns takes a positive whole number, like columns(2)",
                "10: text takes a language code like en_us or ru_ru, not english",
                "10: text key option.FOG names FOG, which is not an option",
                "10: text key value.QUALITY.7 names value 7, which is not one of the values of QUALITY",
                "10: unknown text key title; keys are " + TEXT_KEYS,
                "8: the menu has screens but none named main, the screen it opens on",
                "8: screen options lists NOWHERE, which is neither an option nor a screen",
                "5: profile LOW extends NONE, which is not a profile",
                "6: profile A extends itself: A -> B -> A",
                "7: profile B extends itself: B -> A -> B",
                "10: text key screen.NOWHERE names NOWHERE, which is not a screen",
                "11: text en_us sets profile.LOW twice",
                "2: role shadows is already played by option SHADOWS"), problems);
    }

    @Test
    void optionsAndScreensTheMenuCannotReachAreWarnings() {
        AvelShaderSession.Result result = new AvelShaderTesting().file("main.avsl", """
                option bool SHADOWS = true;
                option bool LOST = true;
                screen main { SHADOWS }
                screen ORPHAN { LOST }
                """).check("main.avsl");
        assertTrue(result.isClean(), () -> describe(result.problems()).toString());
        assertEquals(List.of(
                "4: screen ORPHAN cannot be reached from main",
                "2: option LOST is on no screen reached from main, so players cannot change it"), describe(result.warnings()));
    }
}
