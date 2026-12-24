package dev.elifian.avel.common.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AvelGraphEditCodecTest {
    private static List<AvelGraphEdit> everyOperation() {
        Map<AvelGraphGeometry, AvelGraphShader> shaders = new EnumMap<>(AvelGraphGeometry.class);
        shaders.put(AvelGraphGeometry.ENTITIES, new AvelGraphShader("entities.avsl", "SHADOWS=2;WAVES=true"));
        AvelGraphRaster raster = new AvelGraphRaster(AvelGraphBlend.ALPHA, Map.of("glow", AvelGraphBlend.ADD), AvelGraphDepthTest.TEST_ONLY);
        AvelGraphWork.SceneDraw draw = new AvelGraphWork.SceneDraw("camera", new AvelGraphDrawFilter(Set.of(AvelGraphGeometry.ENTITIES, AvelGraphGeometry.BLOCK_ENTITIES), AvelGraphDrawFilter.Casters.DYNAMIC), 3, shaders, AvelGraphShader.of("solid.avsl"), raster, Map.of(AvelGraphDrawKind.GLINT, new AvelGraphSubDraw(AvelGraphShader.of("glint.avsl"), new AvelGraphRaster(AvelGraphBlend.ADD, Map.of(), AvelGraphDepthTest.HOST))));
        AvelGraphCondition condition = new AvelGraphCondition.Any(List.of(new AvelGraphCondition.Not(new AvelGraphCondition.Flag("rain")), new AvelGraphCondition.All(List.of(new AvelGraphCondition.Parameter("BLOOM"), new AvelGraphCondition.Dimension("minecraft:the_end"))), AvelGraphCondition.NEVER, AvelGraphCondition.ALWAYS));
        AvelGraphNode scene = new AvelGraphNode("outline", draw, List.of(AvelGraphAccess.color("glow"), AvelGraphAccess.previous("history", 1)), condition, new AvelGraphPin.Classic(List.of("glow", "history"), true), false);
        AvelGraphNode fullscreen = new AvelGraphNode("glow", new AvelGraphWork.Fullscreen(AvelGraphShader.of("glow.avsl"), AvelGraphRaster.SCREEN, new AvelGraphViewport(0.5f, 0.25f, 0.0f), true), List.of(AvelGraphAccess.sampled("scene")), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
        List<AvelGraphResource> resources = List.of(
                AvelGraphResource.Texture.of("glow", "RGBA16F", new AvelGraphSize.Scaled(0.5f, 0.5f, AvelGraphSize.Rounding.DOWN)).withClear(new AvelGraphClear.Color(0.1f, 0.2f, 0.3f, 1.0f)),
                AvelGraphResource.Texture.of("volume", "R8", new AvelGraphSize.Fixed(64, 64, 32)).withShape(AvelGraphResource.Shape.TEXTURE_3D, 1).withClear(AvelGraphClear.KEEP).withMipLevels(0),
                AvelGraphResource.Texture.of("shadow", "DEPTH32F", new AvelGraphSize.ShadowMap("sun")).withClear(new AvelGraphClear.Depth(1.0f)),
                AvelGraphResource.Texture.of("screenCopy", "RGBA8", AvelGraphSize.SCREEN).withClear(AvelGraphClear.FOG).withHistory(2),
                AvelGraphResource.Texture.of("rays", "RGBA16F", AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE).withOrigin(AvelGraphResource.Origin.HOST),
                AvelGraphResource.Buffer.of("particles", 32, new AvelGraphSize.Fixed(4096, 1, 1)));
        return List.of(
                new AvelGraphEdit("player", 0, new AvelGraphOperation.SetParameter("EXPOSURE", 1.25)),
                new AvelGraphEdit("player", 0, new AvelGraphOperation.Enable("bloom")),
                new AvelGraphEdit("mod:a", 5, new AvelGraphOperation.Disable("fog")),
                new AvelGraphEdit("mod:a", 5, new AvelGraphOperation.Insert(new AvelGraphPosition.Node("final", AvelGraphOperation.Placement.BEFORE), scene, resources)),
                new AvelGraphEdit("mod:a", 5, new AvelGraphOperation.Insert(new AvelGraphPosition.Anchor(AvelGraphAnchor.TRANSLUCENT, AvelGraphOperation.Placement.AFTER), AvelGraphNode.of("haze", AvelGraphWork.Fullscreen.of(AvelGraphShader.of("haze.avsl"))), List.of())),
                new AvelGraphEdit("mod:b", -2, new AvelGraphOperation.Replace(fullscreen)),
                new AvelGraphEdit("mod:b", -2, new AvelGraphOperation.Replace(new AvelGraphNode("splat", new AvelGraphWork.Compute(AvelGraphShader.of("splat.avsl"), new AvelGraphDispatch.Indirect("args", 16L)), List.of(AvelGraphAccess.of("args", AvelGraphUsage.INDIRECT)), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true))),
                new AvelGraphEdit("mod:b", -2, new AvelGraphOperation.Replace(new AvelGraphNode("blur", new AvelGraphWork.Compute(AvelGraphShader.of("blur.avsl"), new AvelGraphDispatch.Scaled(0.5f, 0.5f)), List.of(), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true))),
                new AvelGraphEdit("mod:b", -2, new AvelGraphOperation.Replace(new AvelGraphNode("fill", new AvelGraphWork.Compute(AvelGraphShader.of("fill.avsl"), new AvelGraphDispatch.Groups(8, 4, 2)), List.of(), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Replace(AvelGraphNode.of("copy", AvelGraphWork.COPY))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Replace(AvelGraphNode.of("mips", AvelGraphWork.MIPMAPS))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Replace(AvelGraphNode.of("flip", AvelGraphWork.FLIP).withPin(new AvelGraphPin.Classic(List.of("glow"), false)))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Replace(AvelGraphNode.of("hud", new AvelGraphWork.External("vendor:hud")))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Remove("debug")),
                new AvelGraphEdit("player", 0, new AvelGraphOperation.Move("blur", new AvelGraphPosition.Node("final", AvelGraphOperation.Placement.AFTER))),
                new AvelGraphEdit("player", 0, new AvelGraphOperation.Move("haze", new AvelGraphPosition.Anchor(AvelGraphAnchor.HAND, AvelGraphOperation.Placement.BEFORE))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Connect("final", AvelGraphAccess.sampled("glow"))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Connect("bloom", new AvelGraphAccess("merged", AvelGraphUsage.SAMPLED, 0, "depthtex0"))),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.Rebind("composite", "depthtex0", "merged")),
                new AvelGraphEdit("mod:c", 1, new AvelGraphOperation.ChangeResource(AvelGraphResource.Buffer.of("particles", 16, new AvelGraphSize.Fixed(128, 1, 1)).withClear(new AvelGraphClear.Color(0, 0, 0, 0)))));
    }

    @Test
    void everyOperationRoundTrips() {
        List<AvelGraphEdit> edits = everyOperation();
        List<String> problems = new ArrayList<>();

        String text = AvelGraphEditCodec.encode(edits).toString();
        List<AvelGraphEdit> decoded = AvelGraphEditCodec.decode(JsonParser.parseString(text), problems);

        assertEquals(List.of(), problems);
        assertEquals(edits, decoded);
    }

    @Test
    void newerFormatSkippedWhole() {
        JsonObject json = AvelGraphEditCodec.encode(everyOperation());
        json.addProperty("format", AvelGraphEditCodec.FORMAT_VERSION + 1);
        List<String> problems = new ArrayList<>();

        assertTrue(AvelGraphEditCodec.decode(json, problems).isEmpty());
        assertEquals(1, problems.size());
    }

    @Test
    void brokenEntrySkippedOthersKept() {
        List<AvelGraphEdit> edits = everyOperation();
        JsonObject json = AvelGraphEditCodec.encode(edits);
        json.getAsJsonArray("edits").get(1).getAsJsonObject().addProperty("op", "teleport");
        json.getAsJsonArray("edits").get(3).getAsJsonObject().getAsJsonObject("node").remove("pin");
        List<String> problems = new ArrayList<>();

        List<AvelGraphEdit> decoded = AvelGraphEditCodec.decode(json, problems);

        assertEquals(edits.size() - 2, decoded.size());
        assertEquals(2, problems.size());
        assertTrue(problems.get(0).startsWith("edit 1 skipped"), problems.get(0));
        assertTrue(problems.get(1).contains("'pin'"), problems.get(1));
    }

    @Test
    void missingFormatReported() {
        List<String> problems = new ArrayList<>();

        assertTrue(AvelGraphEditCodec.decode(JsonParser.parseString("{\"edits\":[]}"), problems).isEmpty());
        assertEquals(1, problems.size());
    }
}
