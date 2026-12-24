package dev.elifian.avel.common.graph;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * JSON form of saved edits: {@code {"format": 1, "edits": [...]}}. Decoding is lenient per edit: an entry that can't
 * be read is reported and skipped, so one broken edit never loses the others.
 */
public final class AvelGraphEditCodec {
    public static final int FORMAT_VERSION = 1;
    private static final String HOST = "host";

    private AvelGraphEditCodec() {
    }

    public static JsonObject encode(List<AvelGraphEdit> edits) {
        JsonObject json = new JsonObject();
        json.addProperty("format", FORMAT_VERSION);
        JsonArray array = new JsonArray();
        for (AvelGraphEdit edit : edits) array.add(encodeEdit(edit));
        json.add("edits", array);
        return json;
    }

    /**
     * Reads edits from json, adding a message to problems for every entry skipped. A document of a newer format is
     * skipped whole, since its entries may mean something this version can't express.
     */
    public static List<AvelGraphEdit> decode(JsonElement json, List<String> problems) {
        List<AvelGraphEdit> edits = new ArrayList<>();
        JsonArray array;
        try {
            JsonObject document = object(json, "document");
            int format = integer(document, "format");
            if (format > FORMAT_VERSION) {
                problems.add("edits use format " + format + ", newer than " + FORMAT_VERSION + "; skipped");
                return edits;
            }
            array = array(document, "edits");
        } catch (JsonParseException exception) {
            problems.add("edits unreadable: " + exception.getMessage());
            return edits;
        }
        for (int i = 0; i < array.size(); i++) {
            try {
                edits.add(decodeEdit(object(array.get(i), "edit")));
            } catch (JsonParseException exception) {
                problems.add("edit " + i + " skipped: " + exception.getMessage());
            }
        }
        return edits;
    }

    private static JsonObject encodeEdit(AvelGraphEdit edit) {
        JsonObject json = new JsonObject();
        json.addProperty("owner", edit.owner());
        json.addProperty("priority", edit.priority());
        AvelGraphOperation operation = edit.operation();
        if (operation instanceof AvelGraphOperation.SetParameter set) {
            json.addProperty("op", "set_parameter");
            json.addProperty("parameter", set.parameter());
            json.addProperty("value", set.value());
        } else if (operation instanceof AvelGraphOperation.Enable enable) {
            json.addProperty("op", "enable");
            json.addProperty("node", enable.node());
        } else if (operation instanceof AvelGraphOperation.Disable disable) {
            json.addProperty("op", "disable");
            json.addProperty("node", disable.node());
        } else if (operation instanceof AvelGraphOperation.Insert insert) {
            json.addProperty("op", "insert");
            json.add("position", encodePosition(insert.position()));
            json.add("node", encodeNode(insert.node()));
            JsonArray resources = new JsonArray();
            for (AvelGraphResource resource : insert.resources()) resources.add(encodeResource(resource));
            json.add("resources", resources);
        } else if (operation instanceof AvelGraphOperation.Replace replace) {
            json.addProperty("op", "replace");
            json.add("node", encodeNode(replace.node()));
        } else if (operation instanceof AvelGraphOperation.Remove remove) {
            json.addProperty("op", "remove");
            json.addProperty("node", remove.node());
        } else if (operation instanceof AvelGraphOperation.Move move) {
            json.addProperty("op", "move");
            json.addProperty("node", move.node());
            json.add("position", encodePosition(move.position()));
        } else if (operation instanceof AvelGraphOperation.Connect connect) {
            json.addProperty("op", "connect");
            json.addProperty("node", connect.node());
            json.add("access", encodeAccess(connect.access()));
        } else if (operation instanceof AvelGraphOperation.Rebind rebind) {
            json.addProperty("op", "rebind");
            json.addProperty("node", rebind.node());
            json.addProperty("resource", rebind.resource());
            json.addProperty("replacement", rebind.replacement());
        } else {
            json.addProperty("op", "change_resource");
            json.add("resource", encodeResource(((AvelGraphOperation.ChangeResource) operation).resource()));
        }
        return json;
    }

    private static AvelGraphEdit decodeEdit(JsonObject json) {
        String op = string(json, "op");
        AvelGraphOperation operation = switch (op) {
            case "set_parameter" -> new AvelGraphOperation.SetParameter(string(json, "parameter"), number(json, "value"));
            case "enable" -> new AvelGraphOperation.Enable(string(json, "node"));
            case "disable" -> new AvelGraphOperation.Disable(string(json, "node"));
            case "insert" -> new AvelGraphOperation.Insert(decodePosition(object(json, "position")), decodeNode(object(json, "node")), decodeResources(array(json, "resources")));
            case "replace" -> new AvelGraphOperation.Replace(decodeNode(object(json, "node")));
            case "remove" -> new AvelGraphOperation.Remove(string(json, "node"));
            case "move" -> new AvelGraphOperation.Move(string(json, "node"), decodePosition(object(json, "position")));
            case "connect" -> new AvelGraphOperation.Connect(string(json, "node"), decodeAccess(object(json, "access")));
            case "rebind" -> new AvelGraphOperation.Rebind(string(json, "node"), string(json, "resource"), string(json, "replacement"));
            case "change_resource" -> new AvelGraphOperation.ChangeResource(decodeResource(object(json, "resource")));
            default -> throw new JsonParseException("unknown operation '" + op + "'");
        };
        return new AvelGraphEdit(string(json, "owner"), integer(json, "priority"), operation);
    }

    private static List<AvelGraphResource> decodeResources(JsonArray array) {
        List<AvelGraphResource> resources = new ArrayList<>();
        for (JsonElement element : array) resources.add(decodeResource(object(element, "resource")));
        return resources;
    }

    private static JsonObject encodeNode(AvelGraphNode node) {
        JsonObject json = new JsonObject();
        json.addProperty("id", node.id());
        json.add("work", encodeWork(node.work()));
        JsonArray accesses = new JsonArray();
        for (AvelGraphAccess access : node.accesses()) accesses.add(encodeAccess(access));
        json.add("accesses", accesses);
        json.add("condition", encodeCondition(node.condition()));
        json.add("pin", encodePin(node.pin()));
        json.addProperty("enabled", node.isEnabled());
        return json;
    }

    private static AvelGraphNode decodeNode(JsonObject json) {
        List<AvelGraphAccess> accesses = new ArrayList<>();
        for (JsonElement element : array(json, "accesses")) accesses.add(decodeAccess(object(element, "access")));
        return new AvelGraphNode(string(json, "id"), decodeWork(object(json, "work")), accesses, decodeCondition(object(json, "condition")), decodePin(object(json, "pin")), bool(json, "enabled"));
    }

    private static JsonObject encodeAccess(AvelGraphAccess access) {
        JsonObject json = new JsonObject();
        json.addProperty("resource", access.resource());
        json.addProperty("usage", name(access.usage()));
        json.addProperty("age", access.age());
        if (!access.binding().equals(access.resource())) json.addProperty("binding", access.binding());
        return json;
    }

    private static AvelGraphAccess decodeAccess(JsonObject json) {
        String resource = string(json, "resource");
        String binding = json.has("binding") ? string(json, "binding") : resource;
        return new AvelGraphAccess(resource, enumValue(AvelGraphUsage.class, string(json, "usage")), integer(json, "age"), binding);
    }

    private static JsonObject encodeWork(AvelGraphWork work) {
        JsonObject json = new JsonObject();
        if (work instanceof AvelGraphWork.SceneDraw draw) {
            json.addProperty("type", "scene_draw");
            json.addProperty("view", draw.view());
            JsonArray geometry = new JsonArray();
            for (AvelGraphGeometry kind : AvelGraphGeometry.values()) {
                if (draw.filter().geometry().contains(kind)) geometry.add(name(kind));
            }
            json.add("geometry", geometry);
            json.addProperty("casters", name(draw.filter().casters()));
            json.addProperty("order", draw.order());
            JsonObject shaders = new JsonObject();
            for (AvelGraphGeometry kind : AvelGraphGeometry.values()) {
                if (draw.shaders().containsKey(kind)) shaders.add(name(kind), encodeShader(draw.shaders().get(kind)));
            }
            json.add("shaders", shaders);
            json.add("default_shader", encodeShader(draw.defaultShader()));
            json.add("raster", encodeRaster(draw.raster()));
            JsonObject subDraws = new JsonObject();
            for (AvelGraphDrawKind kind : AvelGraphDrawKind.values()) {
                AvelGraphSubDraw subDraw = draw.subDraws().get(kind);
                if (subDraw == null) continue;
                JsonObject encoded = new JsonObject();
                encoded.add("shader", encodeShader(subDraw.shader()));
                encoded.add("raster", encodeRaster(subDraw.raster()));
                subDraws.add(name(kind), encoded);
            }
            json.add("sub_draws", subDraws);
        } else if (work instanceof AvelGraphWork.Fullscreen fullscreen) {
            json.addProperty("type", "fullscreen");
            json.add("shader", encodeShader(fullscreen.shader()));
            json.add("raster", encodeRaster(fullscreen.raster()));
            JsonObject viewport = new JsonObject();
            viewport.addProperty("scale", fullscreen.viewport().scale());
            viewport.addProperty("x", fullscreen.viewport().x());
            viewport.addProperty("y", fullscreen.viewport().y());
            json.add("viewport", viewport);
            json.addProperty("windowed", fullscreen.isWindowed());
        } else if (work instanceof AvelGraphWork.Compute compute) {
            json.addProperty("type", "compute");
            json.add("shader", encodeShader(compute.shader()));
            json.add("dispatch", encodeDispatch(compute.dispatch()));
        } else if (work instanceof AvelGraphWork.Copy) {
            json.addProperty("type", "copy");
        } else if (work instanceof AvelGraphWork.Mipmaps) {
            json.addProperty("type", "mipmaps");
        } else if (work instanceof AvelGraphWork.Flip) {
            json.addProperty("type", "flip");
        } else {
            json.addProperty("type", "external");
            json.addProperty("effect", ((AvelGraphWork.External) work).effect());
        }
        return json;
    }

    private static AvelGraphWork decodeWork(JsonObject json) {
        String type = string(json, "type");
        switch (type) {
            case "scene_draw": {
                List<AvelGraphGeometry> geometry = new ArrayList<>();
                for (JsonElement element : array(json, "geometry")) geometry.add(enumValue(AvelGraphGeometry.class, primitiveString(element, "geometry")));
                Map<AvelGraphGeometry, AvelGraphShader> shaders = new EnumMap<>(AvelGraphGeometry.class);
                for (Map.Entry<String, JsonElement> entry : object(json, "shaders").entrySet()) shaders.put(enumValue(AvelGraphGeometry.class, entry.getKey()), decodeShader(object(entry.getValue(), "'" + entry.getKey() + "'")));
                AvelGraphDrawFilter filter = new AvelGraphDrawFilter(new HashSet<>(geometry), enumValue(AvelGraphDrawFilter.Casters.class, string(json, "casters")));
                Map<AvelGraphDrawKind, AvelGraphSubDraw> subDraws = new EnumMap<>(AvelGraphDrawKind.class);
                for (Map.Entry<String, JsonElement> entry : object(json, "sub_draws").entrySet()) {
                    JsonObject subDraw = object(entry.getValue(), "'" + entry.getKey() + "'");
                    subDraws.put(enumValue(AvelGraphDrawKind.class, entry.getKey()), new AvelGraphSubDraw(decodeShader(object(subDraw, "shader")), decodeRaster(object(subDraw, "raster"))));
                }
                return new AvelGraphWork.SceneDraw(string(json, "view"), filter, integer(json, "order"), shaders, decodeShader(object(json, "default_shader")), decodeRaster(object(json, "raster")), subDraws);
            }
            case "fullscreen": {
                JsonObject viewport = object(json, "viewport");
                AvelGraphViewport decodedViewport = new AvelGraphViewport((float) number(viewport, "scale"), (float) number(viewport, "x"), (float) number(viewport, "y"));
                return new AvelGraphWork.Fullscreen(decodeShader(object(json, "shader")), decodeRaster(object(json, "raster")), decodedViewport, bool(json, "windowed"));
            }
            case "compute":
                return new AvelGraphWork.Compute(decodeShader(object(json, "shader")), decodeDispatch(object(json, "dispatch")));
            case "flip":
                return AvelGraphWork.FLIP;
            case "copy":
                return AvelGraphWork.COPY;
            case "mipmaps":
                return AvelGraphWork.MIPMAPS;
            case "external":
                return new AvelGraphWork.External(string(json, "effect"));
            default:
                throw new JsonParseException("unknown work type '" + type + "'");
        }
    }

    private static JsonObject encodeRaster(AvelGraphRaster raster) {
        JsonObject json = new JsonObject();
        json.add("blend", encodeBlend(raster.blend()));
        JsonObject blends = new JsonObject();
        raster.blendByResource().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> blends.add(entry.getKey(), encodeBlend(entry.getValue())));
        json.add("blend_by_resource", blends);
        json.addProperty("depth_compare", raster.depthTest().isHost() ? HOST : name(raster.depthTest().compare()));
        json.addProperty("depth_write", raster.depthTest().writes());
        return json;
    }

    private static AvelGraphRaster decodeRaster(JsonObject json) {
        Map<String, AvelGraphBlend> blends = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : object(json, "blend_by_resource").entrySet()) blends.put(entry.getKey(), decodeBlend(entry.getValue()));
        String compare = string(json, "depth_compare");
        AvelGraphDepthTest depthTest = compare.equals(HOST) ? AvelGraphDepthTest.HOST : new AvelGraphDepthTest(enumValue(AvelGraphDepthTest.Compare.class, compare), bool(json, "depth_write"));
        return new AvelGraphRaster(decodeBlend(json.get("blend")), blends, depthTest);
    }

    private static JsonElement encodeBlend(AvelGraphBlend blend) {
        if (blend.isHost()) return new JsonPrimitive(HOST);
        JsonArray json = new JsonArray();
        json.add(name(blend.sourceColor()));
        json.add(name(blend.destinationColor()));
        json.add(name(blend.sourceAlpha()));
        json.add(name(blend.destinationAlpha()));
        return json;
    }

    private static AvelGraphBlend decodeBlend(JsonElement json) {
        if (json != null && json.isJsonPrimitive() && json.getAsString().equals(HOST)) return AvelGraphBlend.HOST;
        if (json == null || !json.isJsonArray() || json.getAsJsonArray().size() != 4) throw new JsonParseException("a blend is \"host\" or an array of four factors");
        JsonArray factors = json.getAsJsonArray();
        AvelGraphBlend.Factor[] decoded = new AvelGraphBlend.Factor[4];
        for (int i = 0; i < 4; i++) decoded[i] = enumValue(AvelGraphBlend.Factor.class, primitiveString(factors.get(i), "blend factor"));
        return new AvelGraphBlend(decoded[0], decoded[1], decoded[2], decoded[3]);
    }

    private static JsonObject encodeDispatch(AvelGraphDispatch dispatch) {
        JsonObject json = new JsonObject();
        if (dispatch instanceof AvelGraphDispatch.Groups groups) {
            json.addProperty("type", "groups");
            json.addProperty("x", groups.x());
            json.addProperty("y", groups.y());
            json.addProperty("z", groups.z());
        } else if (dispatch instanceof AvelGraphDispatch.Scaled scaled) {
            json.addProperty("type", "scaled");
            json.addProperty("x", scaled.x());
            json.addProperty("y", scaled.y());
        } else if (dispatch instanceof AvelGraphDispatch.ShadowScaled scaled) {
            json.addProperty("type", "shadow_scaled");
            json.addProperty("view", scaled.view());
            json.addProperty("x", scaled.x());
            json.addProperty("y", scaled.y());
        } else {
            AvelGraphDispatch.Indirect indirect = (AvelGraphDispatch.Indirect) dispatch;
            json.addProperty("type", "indirect");
            json.addProperty("buffer", indirect.buffer());
            json.addProperty("offset", indirect.offset());
        }
        return json;
    }

    private static AvelGraphDispatch decodeDispatch(JsonObject json) {
        String type = string(json, "type");
        return switch (type) {
            case "groups" -> new AvelGraphDispatch.Groups(integer(json, "x"), integer(json, "y"), integer(json, "z"));
            case "scaled" -> new AvelGraphDispatch.Scaled((float) number(json, "x"), (float) number(json, "y"));
            case "shadow_scaled" -> new AvelGraphDispatch.ShadowScaled(string(json, "view"), (float) number(json, "x"), (float) number(json, "y"));
            case "indirect" -> new AvelGraphDispatch.Indirect(string(json, "buffer"), wholeNumber(json, "offset"));
            default -> throw new JsonParseException("unknown dispatch type '" + type + "'");
        };
    }

    private static JsonObject encodeCondition(AvelGraphCondition condition) {
        JsonObject json = new JsonObject();
        if (condition instanceof AvelGraphCondition.Always) {
            json.addProperty("type", "always");
        } else if (condition instanceof AvelGraphCondition.Never) {
            json.addProperty("type", "never");
        } else if (condition instanceof AvelGraphCondition.Flag flag) {
            json.addProperty("type", "flag");
            json.addProperty("name", flag.name());
        } else if (condition instanceof AvelGraphCondition.Parameter parameter) {
            json.addProperty("type", "parameter");
            json.addProperty("id", parameter.id());
        } else if (condition instanceof AvelGraphCondition.Dimension dimension) {
            json.addProperty("type", "dimension");
            json.addProperty("id", dimension.id());
        } else if (condition instanceof AvelGraphCondition.Not not) {
            json.addProperty("type", "not");
            json.add("operand", encodeCondition(not.operand()));
        } else {
            boolean isAll = condition instanceof AvelGraphCondition.All;
            List<AvelGraphCondition> operands = isAll ? ((AvelGraphCondition.All) condition).operands() : ((AvelGraphCondition.Any) condition).operands();
            json.addProperty("type", isAll ? "all" : "any");
            JsonArray array = new JsonArray();
            for (AvelGraphCondition operand : operands) array.add(encodeCondition(operand));
            json.add("operands", array);
        }
        return json;
    }

    private static AvelGraphCondition decodeCondition(JsonObject json) {
        String type = string(json, "type");
        switch (type) {
            case "always":
                return AvelGraphCondition.ALWAYS;
            case "never":
                return AvelGraphCondition.NEVER;
            case "flag":
                return new AvelGraphCondition.Flag(string(json, "name"));
            case "parameter":
                return new AvelGraphCondition.Parameter(string(json, "id"));
            case "dimension":
                return new AvelGraphCondition.Dimension(string(json, "id"));
            case "not":
                return new AvelGraphCondition.Not(decodeCondition(object(json, "operand")));
            case "all":
            case "any": {
                List<AvelGraphCondition> operands = new ArrayList<>();
                for (JsonElement element : array(json, "operands")) operands.add(decodeCondition(object(element, "operand")));
                return type.equals("all") ? new AvelGraphCondition.All(operands) : new AvelGraphCondition.Any(operands);
            }
            default:
                throw new JsonParseException("unknown condition type '" + type + "'");
        }
    }

    private static JsonObject encodePin(AvelGraphPin pin) {
        JsonObject json = new JsonObject();
        if (!(pin instanceof AvelGraphPin.Classic classic)) {
            json.addProperty("type", "free");
            return json;
        }
        json.addProperty("type", "classic");
        json.add("flips_after", strings(classic.flipsAfter()));
        json.addProperty("writes_alternate", classic.writesAlternate());
        return json;
    }

    private static AvelGraphPin decodePin(JsonObject json) {
        String type = string(json, "type");
        if (type.equals("free")) return AvelGraphPin.FREE;
        if (!type.equals("classic")) throw new JsonParseException("unknown pin type '" + type + "'");
        return new AvelGraphPin.Classic(strings(array(json, "flips_after")), bool(json, "writes_alternate"));
    }

    private static JsonObject encodeShader(AvelGraphShader shader) {
        JsonObject json = new JsonObject();
        json.addProperty("program", shader.program());
        json.addProperty("variant", shader.variant());
        return json;
    }

    private static AvelGraphShader decodeShader(JsonObject json) {
        return new AvelGraphShader(string(json, "program"), string(json, "variant"));
    }

    private static JsonObject encodeResource(AvelGraphResource resource) {
        JsonObject json = new JsonObject();
        json.addProperty("id", resource.id());
        json.addProperty("origin", name(resource.origin()));
        json.add("size", encodeSize(resource.size()));
        json.addProperty("history", resource.history());
        json.add("clear", encodeClear(resource.clear()));
        if (resource instanceof AvelGraphResource.Texture texture) {
            json.addProperty("type", "texture");
            json.addProperty("shape", name(texture.shape()));
            json.addProperty("format", texture.format());
            json.addProperty("layers", texture.layers());
            json.addProperty("mip_levels", texture.mipLevels());
            JsonObject sampler = new JsonObject();
            sampler.addProperty("filter", name(texture.sampler().filter()));
            sampler.addProperty("mip_filter", name(texture.sampler().mipFilter()));
            sampler.addProperty("wrap", name(texture.sampler().wrap()));
            json.add("sampler", sampler);
        } else {
            json.addProperty("type", "buffer");
            json.addProperty("stride", ((AvelGraphResource.Buffer) resource).stride());
        }
        return json;
    }

    private static AvelGraphResource decodeResource(JsonObject json) {
        String type = string(json, "type");
        String id = string(json, "id");
        AvelGraphResource.Origin origin = enumValue(AvelGraphResource.Origin.class, string(json, "origin"));
        AvelGraphSize size = decodeSize(object(json, "size"));
        int history = integer(json, "history");
        AvelGraphClear clear = decodeClear(object(json, "clear"));
        if (type.equals("texture")) return new AvelGraphResource.Texture(id, origin, enumValue(AvelGraphResource.Shape.class, string(json, "shape")), string(json, "format"), size, integer(json, "layers"), integer(json, "mip_levels"), history, clear, decodeSampler(object(json, "sampler")));
        if (type.equals("buffer")) return new AvelGraphResource.Buffer(id, origin, wholeNumber(json, "stride"), size, history, clear);
        throw new JsonParseException("unknown resource type '" + type + "'");
    }

    private static JsonObject encodeSize(AvelGraphSize size) {
        JsonObject json = new JsonObject();
        if (size instanceof AvelGraphSize.Render) {
            json.addProperty("type", "render");
        } else if (size instanceof AvelGraphSize.Screen) {
            json.addProperty("type", "screen");
        } else if (size instanceof AvelGraphSize.Scaled scaled) {
            json.addProperty("type", "scaled");
            json.addProperty("x", scaled.x());
            json.addProperty("y", scaled.y());
            json.addProperty("rounding", name(scaled.rounding()));
        } else if (size instanceof AvelGraphSize.Fixed fixed) {
            json.addProperty("type", "fixed");
            json.addProperty("width", fixed.width());
            json.addProperty("height", fixed.height());
            json.addProperty("depth", fixed.depth());
        } else {
            json.addProperty("type", "shadow_map");
            json.addProperty("view", ((AvelGraphSize.ShadowMap) size).view());
        }
        return json;
    }

    private static AvelGraphSize decodeSize(JsonObject json) {
        String type = string(json, "type");
        return switch (type) {
            case "render" -> AvelGraphSize.RENDER;
            case "screen" -> AvelGraphSize.SCREEN;
            case "scaled" -> new AvelGraphSize.Scaled((float) number(json, "x"), (float) number(json, "y"), enumValue(AvelGraphSize.Rounding.class, string(json, "rounding")));
            case "fixed" -> new AvelGraphSize.Fixed(integer(json, "width"), integer(json, "height"), integer(json, "depth"));
            case "shadow_map" -> new AvelGraphSize.ShadowMap(string(json, "view"));
            default -> throw new JsonParseException("unknown size type '" + type + "'");
        };
    }

    private static JsonObject encodePosition(AvelGraphPosition position) {
        JsonObject json = new JsonObject();
        if (position instanceof AvelGraphPosition.Node node) json.addProperty("node", node.node());
        else json.addProperty("anchor", name(((AvelGraphPosition.Anchor) position).anchor()));
        json.addProperty("placement", name(position.placement()));
        return json;
    }

    private static AvelGraphPosition decodePosition(JsonObject json) {
        AvelGraphOperation.Placement placement = enumValue(AvelGraphOperation.Placement.class, string(json, "placement"));
        if (json.has("anchor")) return new AvelGraphPosition.Anchor(enumValue(AvelGraphAnchor.class, string(json, "anchor")), placement);
        return new AvelGraphPosition.Node(string(json, "node"), placement);
    }

    private static AvelGraphSampler decodeSampler(JsonObject json) {
        return new AvelGraphSampler(enumValue(AvelGraphSampler.Filter.class, string(json, "filter")), enumValue(AvelGraphSampler.MipFilter.class, string(json, "mip_filter")), enumValue(AvelGraphSampler.Wrap.class, string(json, "wrap")));
    }

    private static JsonObject encodeClear(AvelGraphClear clear) {
        JsonObject json = new JsonObject();
        if (clear instanceof AvelGraphClear.When when) {
            json.addProperty("type", "when");
            json.add("condition", encodeCondition(when.condition()));
            json.add("clear", encodeClear(when.clear()));
        } else if (clear instanceof AvelGraphClear.Keep) {
            json.addProperty("type", "keep");
        } else if (clear instanceof AvelGraphClear.DontCare) {
            json.addProperty("type", "dont_care");
        } else if (clear instanceof AvelGraphClear.Fog) {
            json.addProperty("type", "fog");
        } else if (clear instanceof AvelGraphClear.Color color) {
            json.addProperty("type", "color");
            JsonArray rgba = new JsonArray();
            rgba.add(color.red());
            rgba.add(color.green());
            rgba.add(color.blue());
            rgba.add(color.alpha());
            json.add("rgba", rgba);
        } else {
            json.addProperty("type", "depth");
            json.addProperty("depth", ((AvelGraphClear.Depth) clear).depth());
        }
        return json;
    }

    private static AvelGraphClear decodeClear(JsonObject json) {
        String type = string(json, "type");
        switch (type) {
            case "keep":
                return AvelGraphClear.KEEP;
            case "dont_care":
                return AvelGraphClear.DONT_CARE;
            case "fog":
                return AvelGraphClear.FOG;
            case "depth":
                return new AvelGraphClear.Depth((float) number(json, "depth"));
            case "when":
                return new AvelGraphClear.When(decodeCondition(object(json, "condition")), decodeClear(object(json, "clear")));
            case "color": {
                JsonArray rgba = array(json, "rgba");
                if (rgba.size() != 4) throw new JsonParseException("a clear color has four channels");
                return new AvelGraphClear.Color(channel(rgba.get(0)), channel(rgba.get(1)), channel(rgba.get(2)), channel(rgba.get(3)));
            }
            default:
                throw new JsonParseException("unknown clear type '" + type + "'");
        }
    }

    private static float channel(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) throw new JsonParseException("a color channel is a number");
        return element.getAsFloat();
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) array.add(value);
        return array;
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>();
        for (JsonElement element : array) values.add(primitiveString(element, "resource id"));
        return values;
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String name) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(name)) return constant;
        }
        throw new JsonParseException("unknown " + type.getSimpleName() + " '" + name + "'");
    }

    private static JsonObject object(JsonElement element, String what) {
        if (element == null || !element.isJsonObject()) throw new JsonParseException(what + " is not an object");
        return element.getAsJsonObject();
    }

    private static JsonObject object(JsonObject json, String key) {
        return object(json.get(key), "'" + key + "'");
    }

    private static JsonArray array(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonArray()) throw new JsonParseException("'" + key + "' is not an array");
        return element.getAsJsonArray();
    }

    private static JsonPrimitive primitive(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive()) throw new JsonParseException("'" + key + "' is missing");
        return element.getAsJsonPrimitive();
    }

    private static String primitiveString(JsonElement element, String what) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) throw new JsonParseException(what + " is not a string");
        return element.getAsString();
    }

    private static String string(JsonObject json, String key) {
        return primitiveString(json.get(key), "'" + key + "'");
    }

    private static double number(JsonObject json, String key) {
        JsonPrimitive primitive = primitive(json, key);
        if (!primitive.isNumber()) throw new JsonParseException("'" + key + "' is not a number");
        return primitive.getAsDouble();
    }

    private static int integer(JsonObject json, String key) {
        long value = wholeNumber(json, key);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) throw new JsonParseException("'" + key + "' is out of range");
        return (int) value;
    }

    private static long wholeNumber(JsonObject json, String key) {
        JsonPrimitive primitive = primitive(json, key);
        if (!primitive.isNumber()) throw new JsonParseException("'" + key + "' is not a number");
        try {
            return primitive.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException exception) {
            throw new JsonParseException("'" + key + "' is not a whole number");
        }
    }

    private static boolean bool(JsonObject json, String key) {
        JsonPrimitive primitive = primitive(json, key);
        if (!primitive.isBoolean()) throw new JsonParseException("'" + key + "' is not a boolean");
        return primitive.getAsBoolean();
    }
}
