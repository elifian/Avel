package dev.elifian.avel.common.graph;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Static checks of a pipeline; every problem names the node and the resource it is about. */
public final class AvelGraphValidator {
    public static final int MAX_COLOR_ATTACHMENTS = 8;

    private final AvelGraphPipeline pipeline;
    private final List<AvelGraphProblem> problems = new ArrayList<>();
    private final Map<String, AvelGraphView> views = new HashMap<>();
    private final Map<String, AvelGraphResource> resources = new HashMap<>();
    private final Map<String, AvelGraphParameter> parameters = new HashMap<>();
    private final Map<AvelGraphGeometry, String> cameraClaims = new EnumMap<>(AvelGraphGeometry.class);

    private AvelGraphValidator(AvelGraphPipeline pipeline) {
        this.pipeline = pipeline;
    }

    static List<AvelGraphProblem> validate(AvelGraphPipeline pipeline) {
        AvelGraphValidator validator = new AvelGraphValidator(pipeline);
        validator.validateViews();
        validator.validateParameters();
        validator.validateResources();
        validator.validateNodes();
        return validator.problems;
    }

    private void problem(String node, String resource, String message) {
        this.problems.add(new AvelGraphProblem(node, resource, message));
    }

    private <T> boolean register(Map<String, T> registry, String id, T value, String kind) {
        if (id.isBlank()) {
            problem(null, id, kind + " without id");
            return false;
        }
        if (registry.putIfAbsent(id, value) == null) return true;
        problem(null, id, "duplicate " + kind + " id");
        return false;
    }

    private void validateViews() {
        int cameras = 0;
        for (AvelGraphView view : this.pipeline.views()) {
            if (!register(this.views, view.id(), view, "view")) continue;
            if (view instanceof AvelGraphView.Camera) cameras++;
            if (view instanceof AvelGraphView.Shadow shadow && shadow.cascades() < 1) problem(null, view.id(), "a shadow view needs at least one cascade, got " + shadow.cascades());
        }
        if (cameras > 1) problem(null, null, "a pipeline has at most one camera view, got " + cameras);
    }

    private void validateParameters() {
        for (AvelGraphParameter parameter : this.pipeline.parameters()) {
            String id = parameter.id();
            if (!register(this.parameters, id, parameter, "parameter")) continue;
            if (parameter.type() == AvelGraphParameter.Type.BOOL && (parameter.minimum() != 0.0 || parameter.maximum() != 1.0)) problem(null, id, "a toggle ranges over 0..1");
            if (!(parameter.minimum() <= parameter.maximum())) {
                problem(null, id, "minimum " + parameter.minimum() + " is above maximum " + parameter.maximum());
                continue;
            }
            String defaultRejection = parameter.rejects(parameter.defaultValue());
            if (defaultRejection != null) problem(null, id, "default " + defaultRejection);
            String valueRejection = parameter.rejects(parameter.value());
            if (valueRejection != null) problem(null, id, valueRejection);
        }
    }

    private void validateResources() {
        for (AvelGraphResource resource : this.pipeline.resources()) {
            String id = resource.id();
            if (!register(this.resources, id, resource, "resource")) continue;
            if (resource.history() < 0) problem(null, id, "negative history " + resource.history());
            if (resource.origin() == AvelGraphResource.Origin.HOST) {
                if (!(resource.clear() instanceof AvelGraphClear.Keep)) problem(null, id, "the host owns this resource; its clear must be KEEP");
                if (resource.history() > 0) problem(null, id, "the host owns this resource; it can't keep history");
            }
            if (resource instanceof AvelGraphResource.Texture texture) validateTexture(texture);
            else validateBuffer((AvelGraphResource.Buffer) resource);
        }
    }

    private void validateTexture(AvelGraphResource.Texture texture) {
        String id = texture.id();
        boolean isVolume = texture.shape() == AvelGraphResource.Shape.TEXTURE_3D;
        validateSize(id, texture.size(), isVolume);
        if (texture.format().isBlank()) problem(null, id, "texture without format");
        if (isVolume && !(texture.size() instanceof AvelGraphSize.Fixed)) problem(null, id, "a 3D texture needs a fixed size");
        if (isVolume && texture.isDepth()) problem(null, id, "a 3D texture can't hold depth");
        if (texture.shape() == AvelGraphResource.Shape.ARRAY && texture.layers() < 1) problem(null, id, "an array texture needs at least one layer");
        if (texture.shape() != AvelGraphResource.Shape.ARRAY && texture.layers() != 1) problem(null, id, "only array textures have layers");
        if (texture.mipLevels() < 0) problem(null, id, "negative mip level count " + texture.mipLevels());
        AvelGraphClear clear = texture.clear().value();
        if (texture.isDepth() && (clear instanceof AvelGraphClear.Color || clear instanceof AvelGraphClear.Fog)) problem(null, id, "a depth texture clears to a depth, not a color");
        if (!texture.isDepth() && clear instanceof AvelGraphClear.Depth) problem(null, id, "a color texture clears to a color, not a depth");
        if (texture.clear() instanceof AvelGraphClear.When && (clear instanceof AvelGraphClear.Keep || clear instanceof AvelGraphClear.DontCare || clear instanceof AvelGraphClear.When)) problem(null, id, "a conditional clear needs a clear value");
    }

    private void validateBuffer(AvelGraphResource.Buffer buffer) {
        String id = buffer.id();
        validateSize(id, buffer.size(), true);
        if (buffer.stride() <= 0) problem(null, id, "a buffer needs a positive stride, got " + buffer.stride());
        AvelGraphClear clear = buffer.clear();
        boolean clearsToZero = clear instanceof AvelGraphClear.Keep || clear instanceof AvelGraphClear.DontCare || clear.equals(AvelGraphClear.TRANSPARENT);
        if (!clearsToZero) problem(null, id, "a buffer clears only to zero");
    }

    private void validateSize(String id, AvelGraphSize size, boolean hasDepth) {
        if (size instanceof AvelGraphSize.Scaled scaled && !(scaled.x() > 0.0f && scaled.y() > 0.0f)) problem(null, id, "a scaled size needs positive factors");
        if (size instanceof AvelGraphSize.Fixed fixed) {
            if (fixed.width() < 1 || fixed.height() < 1 || fixed.depth() < 1) problem(null, id, "a fixed size needs every extent at least 1");
            if (!hasDepth && fixed.depth() != 1) problem(null, id, "only 3D textures and buffers have depth");
        }
        if (size instanceof AvelGraphSize.ShadowMap shadowMap && !(this.views.get(shadowMap.view()) instanceof AvelGraphView.Shadow)) problem(null, id, "its size follows '" + shadowMap.view() + "', which is not a shadow view");
    }

    private void validateNodes() {
        Set<String> ids = new HashSet<>();
        for (AvelGraphNode node : this.pipeline.nodes()) {
            if (node.id().isBlank()) {
                problem(node.id(), null, "node without id");
                continue;
            }
            if (!ids.add(node.id())) {
                problem(node.id(), null, "duplicate node id");
                continue;
            }
            if (node.isEnabled()) validateNode(node);
        }
    }

    private void validateNode(AvelGraphNode node) {
        validateCondition(node.id(), node.condition());
        List<AvelGraphAccess> accesses = new ArrayList<>();
        Set<AvelGraphAccess> seen = new HashSet<>();
        for (AvelGraphAccess access : node.accesses()) {
            String id = access.resource();
            if (!seen.add(access)) problem(node.id(), id, "declares the same access twice");
            AvelGraphResource resource = this.resources.get(id);
            if (resource == null) {
                problem(node.id(), id, "unknown resource");
                continue;
            }
            if (!fits(access.usage(), resource)) problem(node.id(), id, "a " + kindName(resource) + " can't be used as " + access.usage());
            if (access.age() < 0) problem(node.id(), id, "negative age " + access.age());
            else if (access.age() > 0 && access.usage().writes()) problem(node.id(), id, "writes an earlier frame; history is read-only");
            else if (access.age() > resource.history()) problem(node.id(), id, "reads " + access.age() + " frames back, but the resource keeps " + resource.history());
            if (access.usage() == AvelGraphUsage.MIPMAP && resource instanceof AvelGraphResource.Texture texture && texture.mipLevels() == 1) problem(node.id(), id, "generates mipmaps of a texture with one level");
            if (!access.binding().equals(id)) validateBinding(node.id(), access, resource);
            accesses.add(access);
        }
        validateWork(node, accesses);
        validatePin(node);
        validateFeedback(node, accesses);
    }

    /**
     * A program declared the binding for the resource of that name, so a replacement must fit the same declaration:
     * a buffer for a buffer, a texture of the same shape and sample type for a texture. A colour attachment binds under
     * the name of the output its program draws.
     */
    private void validateBinding(String node, AvelGraphAccess access, AvelGraphResource replacement) {
        String id = access.resource();
        if (!access.usage().isBinding() && access.usage() != AvelGraphUsage.COLOR_ATTACHMENT) {
            problem(node, id, "a " + access.usage() + " access can't take another binding name");
            return;
        }
        AvelGraphResource bound = this.resources.get(access.binding());
        if (bound == null) return;
        if (bound instanceof AvelGraphResource.Texture boundTexture && replacement instanceof AvelGraphResource.Texture texture) {
            if (boundTexture.shape() != texture.shape()) problem(node, id, "binds as " + access.binding() + ", a " + boundTexture.shape() + ", but is a " + texture.shape());
            if (sampleType(boundTexture.format()) != sampleType(texture.format())) problem(node, id, "binds as " + access.binding() + " of format " + boundTexture.format() + ", which samples another type than " + texture.format());
        } else if (bound.getClass() != replacement.getClass()) {
            problem(node, id, "binds as " + access.binding() + ", a " + kindName(bound) + ", but is a " + kindName(replacement));
        }
    }

    /** Value type a sampler of the format returns; depth and normalized formats sample as floats. */
    private static char sampleType(String format) {
        if (format.endsWith("UI")) return 'u';
        return format.endsWith("I") ? 'i' : 'f';
    }

    private void validateCondition(String node, AvelGraphCondition condition) {
        if (condition instanceof AvelGraphCondition.Parameter parameter && !this.parameters.containsKey(parameter.id())) problem(node, parameter.id(), "condition on unknown parameter");
        if (condition instanceof AvelGraphCondition.Flag flag && flag.name().isBlank()) problem(node, null, "condition on a flag without name");
        if (condition instanceof AvelGraphCondition.Dimension dimension && dimension.id().isBlank()) problem(node, null, "condition on a dimension without id");
        if (condition instanceof AvelGraphCondition.Not not) validateCondition(node, not.operand());
        if (condition instanceof AvelGraphCondition.All all) {
            for (AvelGraphCondition operand : all.operands()) validateCondition(node, operand);
        }
        if (condition instanceof AvelGraphCondition.Any any) {
            for (AvelGraphCondition operand : any.operands()) validateCondition(node, operand);
        }
    }

    private void validateWork(AvelGraphNode node, List<AvelGraphAccess> accesses) {
        AvelGraphWork work = node.work();
        if (work instanceof AvelGraphWork.External external) {
            if (external.effect().isBlank()) problem(node.id(), null, "external node without effect id");
            return;
        }
        if (work instanceof AvelGraphWork.Flip) {
            if (!accesses.isEmpty()) problem(node.id(), null, "a flip node has no accesses");
            if (!(node.pin() instanceof AvelGraphPin.Classic classic) || classic.flipsAfter().isEmpty()) problem(node.id(), null, "a flip node needs a classic pin listing what it flips");
            return;
        }
        boolean draws = work instanceof AvelGraphWork.SceneDraw || work instanceof AvelGraphWork.Fullscreen;
        for (AvelGraphAccess access : accesses) {
            AvelGraphUsage usage = access.usage();
            if (usage.isAttachment() && !draws) problem(node.id(), access.resource(), "only draw nodes have attachments, not " + usage);
            if ((usage == AvelGraphUsage.COPY_SOURCE || usage == AvelGraphUsage.COPY_TARGET) && !(work instanceof AvelGraphWork.Copy)) problem(node.id(), access.resource(), "only copy nodes use " + usage);
            if (usage == AvelGraphUsage.MIPMAP && !(work instanceof AvelGraphWork.Mipmaps)) problem(node.id(), access.resource(), "only mipmap nodes use " + usage);
        }
        if (draws) validateAttachments(node, accesses);
        if (work instanceof AvelGraphWork.SceneDraw draw) validateSceneDraw(node, draw, accesses);
        if (work instanceof AvelGraphWork.Fullscreen fullscreen) validateFullscreen(node, fullscreen, accesses);
        if (work instanceof AvelGraphWork.Compute compute) validateCompute(node, compute, accesses);
        if (work instanceof AvelGraphWork.Copy) validateCopy(node, accesses);
        if (work instanceof AvelGraphWork.Mipmaps && (accesses.size() != 1 || accesses.get(0).usage() != AvelGraphUsage.MIPMAP)) problem(node.id(), null, "a mipmap node has exactly one MIPMAP access");
    }

    private void validateAttachments(AvelGraphNode node, List<AvelGraphAccess> accesses) {
        AvelGraphSize size = null;
        int colors = 0;
        int depths = 0;
        for (AvelGraphAccess access : accesses) {
            if (!access.usage().isAttachment()) continue;
            if (access.usage() == AvelGraphUsage.COLOR_ATTACHMENT) colors++;
            else depths++;
            AvelGraphSize attachmentSize = this.resources.get(access.resource()).size();
            if (size == null) size = attachmentSize;
            else if (!size.equals(attachmentSize)) problem(node.id(), access.resource(), "attachment size " + attachmentSize + " differs from " + size);
        }
        if (colors + depths == 0) problem(node.id(), null, "draws nothing: no attachment");
        // A scene draw attaches what each of its programs writes, so only the program limits its targets.
        if (colors > MAX_COLOR_ATTACHMENTS && !(node.work() instanceof AvelGraphWork.SceneDraw)) problem(node.id(), null, "draws to " + colors + " color attachments, at most " + MAX_COLOR_ATTACHMENTS);
        if (depths > 1) problem(node.id(), null, "has " + depths + " depth attachments, at most one");
    }

    private void validateBlends(AvelGraphNode node, AvelGraphRaster raster, List<AvelGraphAccess> accesses) {
        for (String resource : raster.blendByResource().keySet()) {
            if (!accesses.contains(AvelGraphAccess.color(resource))) problem(node.id(), resource, "blends a resource it doesn't draw to");
        }
    }

    private void validateSceneDraw(AvelGraphNode node, AvelGraphWork.SceneDraw draw, List<AvelGraphAccess> accesses) {
        AvelGraphDrawFilter filter = draw.filter();
        if (draw.defaultShader().isBlank()) problem(node.id(), null, "scene draw without default shader");
        if (filter.geometry().isEmpty()) problem(node.id(), null, "draws no geometry");
        for (AvelGraphGeometry geometry : draw.shaders().keySet()) {
            if (!filter.geometry().contains(geometry)) problem(node.id(), null, "has a shader for " + geometry + ", which it doesn't draw");
        }
        validateBlends(node, draw.raster(), accesses);
        for (Map.Entry<AvelGraphDrawKind, AvelGraphSubDraw> subDraw : draw.subDraws().entrySet()) {
            if (subDraw.getValue().shader().isBlank()) problem(node.id(), null, "sub-draw " + subDraw.getKey() + " without shader");
            validateBlends(node, subDraw.getValue().raster(), accesses);
        }
        AvelGraphView view = this.views.get(draw.view());
        if (view == null) {
            problem(node.id(), draw.view(), "unknown view");
            return;
        }
        if (filter.casters() != AvelGraphDrawFilter.Casters.ALL && !(view instanceof AvelGraphView.Shadow)) problem(node.id(), draw.view(), "only shadow views filter casters");
        if (view instanceof AvelGraphView.Shadow shadow && shadow.cascades() > 1) validateCascades(node, shadow, accesses);
        if (view instanceof AvelGraphView.Shadow && isMixedShadowSegment(filter)) problem(node.id(), draw.view(), "draws opaque and translucent shadow casters together; split them into two draws");
        if (view instanceof AvelGraphView.Camera) validateCameraDraw(node, filter);
    }

    private static boolean isMixedShadowSegment(AvelGraphDrawFilter filter) {
        boolean hasTranslucent = false;
        boolean hasOpaque = false;
        for (AvelGraphGeometry geometry : filter.geometry()) {
            if (geometry.isTranslucent()) hasTranslucent = true;
            else hasOpaque = true;
        }
        return hasTranslucent && hasOpaque;
    }

    private void validateCascades(AvelGraphNode node, AvelGraphView.Shadow shadow, List<AvelGraphAccess> accesses) {
        for (AvelGraphAccess access : accesses) {
            if (!access.usage().isAttachment()) continue;
            AvelGraphResource resource = this.resources.get(access.resource());
            boolean holdsCascades = resource instanceof AvelGraphResource.Texture texture && texture.shape() == AvelGraphResource.Shape.ARRAY && texture.layers() >= shadow.cascades();
            if (!holdsCascades) problem(node.id(), access.resource(), "view '" + shadow.id() + "' has " + shadow.cascades() + " cascades; its attachments need array textures with as many layers");
        }
    }

    private void validateCameraDraw(AvelGraphNode node, AvelGraphDrawFilter filter) {
        AvelGraphGeometry first = filter.first();
        AvelGraphGeometry last = filter.last();
        if (first != null && first.anchor() != last.anchor()) problem(node.id(), null, "draws " + first + " and " + last + ", which the host issues in different segments; split the node");
        for (AvelGraphGeometry geometry : filter.geometry()) {
            String previous = this.cameraClaims.putIfAbsent(geometry, node.id());
            if (previous != null) problem(node.id(), null, "draws " + geometry + ", which node '" + previous + "' already draws in the camera view");
        }
    }

    private void validateFullscreen(AvelGraphNode node, AvelGraphWork.Fullscreen fullscreen, List<AvelGraphAccess> accesses) {
        if (fullscreen.shader().isBlank()) problem(node.id(), null, "fullscreen node without shader");
        AvelGraphRaster raster = fullscreen.raster();
        boolean usesHostState = raster.blend().isHost() || raster.depthTest().isHost() || raster.blendByResource().containsValue(AvelGraphBlend.HOST);
        if (usesHostState) problem(node.id(), null, "only scene draws keep the host's blend or depth state");
        AvelGraphViewport viewport = fullscreen.viewport();
        if (!(viewport.scale() > 0.0f && viewport.scale() <= 1.0f)) problem(node.id(), null, "viewport scale " + viewport.scale() + " is outside (0, 1]");
        boolean drawsColor = false;
        for (AvelGraphAccess access : accesses) drawsColor |= access.usage() == AvelGraphUsage.COLOR_ATTACHMENT;
        if (!drawsColor) problem(node.id(), null, "a fullscreen node draws at least one color attachment");
        validateBlends(node, fullscreen.raster(), accesses);
    }

    private void validateCompute(AvelGraphNode node, AvelGraphWork.Compute compute, List<AvelGraphAccess> accesses) {
        if (compute.shader().isBlank()) problem(node.id(), null, "compute node without shader");
        AvelGraphDispatch dispatch = compute.dispatch();
        if (dispatch instanceof AvelGraphDispatch.Groups groups && (groups.x() < 1 || groups.y() < 1 || groups.z() < 1)) problem(node.id(), null, "dispatches an empty group count");
        if (dispatch instanceof AvelGraphDispatch.Scaled scaled && !(scaled.x() > 0.0f && scaled.y() > 0.0f)) problem(node.id(), null, "a scaled dispatch needs positive factors");
        if (dispatch instanceof AvelGraphDispatch.ShadowScaled scaled) {
            if (!(scaled.x() > 0.0f && scaled.y() > 0.0f)) problem(node.id(), null, "a scaled dispatch needs positive factors");
            if (!(this.views.get(scaled.view()) instanceof AvelGraphView.Shadow)) problem(node.id(), null, "dispatches over '" + scaled.view() + "', which is not a shadow view");
        }
        if (dispatch instanceof AvelGraphDispatch.Indirect indirect && !accesses.contains(AvelGraphAccess.of(indirect.buffer(), AvelGraphUsage.INDIRECT))) problem(node.id(), indirect.buffer(), "dispatches from a buffer without an INDIRECT access to it");
    }

    private void validateCopy(AvelGraphNode node, List<AvelGraphAccess> accesses) {
        AvelGraphAccess source = null;
        AvelGraphAccess target = null;
        for (AvelGraphAccess access : accesses) {
            if (access.usage() == AvelGraphUsage.COPY_SOURCE && source == null) source = access;
            else if (access.usage() == AvelGraphUsage.COPY_TARGET && target == null) target = access;
        }
        if (accesses.size() != 2 || source == null || target == null) {
            problem(node.id(), null, "a copy node has exactly one COPY_SOURCE and one COPY_TARGET access");
            return;
        }
        if (source.resource().equals(target.resource())) problem(node.id(), source.resource(), "copies a resource onto itself");
        else if (!kindName(this.resources.get(source.resource())).equals(kindName(this.resources.get(target.resource())))) problem(node.id(), target.resource(), "copies a " + kindName(this.resources.get(source.resource())) + " into a " + kindName(this.resources.get(target.resource())));
    }

    private void validatePin(AvelGraphNode node) {
        if (!(node.pin() instanceof AvelGraphPin.Classic classic)) return;
        for (String id : classic.flipsAfter()) {
            AvelGraphResource resource = this.resources.get(id);
            if (resource == null) problem(node.id(), id, "flips unknown resource");
            else if (!(resource instanceof AvelGraphResource.Texture)) problem(node.id(), id, "only textures flip");
            else if (resource.origin() == AvelGraphResource.Origin.HOST) problem(node.id(), id, "the host owns this texture; it can't flip");
            else if (resource.history() > 0) problem(node.id(), id, "a texture with history can't flip");
        }
    }

    private void validateFeedback(AvelGraphNode node, List<AvelGraphAccess> accesses) {
        Set<String> reported = new HashSet<>();
        for (AvelGraphAccess read : accesses) {
            if (!read.usage().isSnapshotRead() || read.age() != 0 || reported.contains(read.resource())) continue;
            if (!writesNow(accesses, read.resource())) continue;
            reported.add(read.resource());
            AvelGraphResource resource = this.resources.get(read.resource());
            if (resource.origin() == AvelGraphResource.Origin.HOST && readsLiveDepth(node, resource)) continue;
            if (resource.origin() == AvelGraphResource.Origin.HOST) problem(node.id(), read.resource(), "samples and writes a host resource in one node");
            else if (resource.history() > 0) problem(node.id(), read.resource(), "samples and writes a resource with history in one node; read its previous frame instead");
            else if (node.pin() instanceof AvelGraphPin.Free) validateFreeFeedback(node, accesses, read.resource());
        }
    }

    /** Iris packs sample the depth their own scene draws test against; the host's texture stays bound as both, as in Iris. */
    private static boolean readsLiveDepth(AvelGraphNode node, AvelGraphResource resource) {
        return node.pin() instanceof AvelGraphPin.Classic && node.work() instanceof AvelGraphWork.SceneDraw && resource instanceof AvelGraphResource.Texture texture && texture.isDepth();
    }

    /** A free node writes the other texture of the pair, so it must write every texel; see {@link AvelGraphAccess}. */
    private void validateFreeFeedback(AvelGraphNode node, List<AvelGraphAccess> accesses, String resource) {
        if (node.work() instanceof AvelGraphWork.SceneDraw) problem(node.id(), resource, "a scene draw samples what it draws; its batches would cover only part of the other texture of the pair");
        else if (node.work() instanceof AvelGraphWork.Fullscreen fullscreen && !fullscreen.viewport().isFull()) problem(node.id(), resource, "samples a resource it draws through a partial viewport; texels outside it would stay stale in the other texture of the pair");
        else if (blendsInto(node.work(), resource)) problem(node.id(), resource, "blends into a resource it samples; the write goes to the other texture of the pair");
        else if (modifiesInPlace(accesses, resource)) problem(node.id(), resource, "modifies a resource in place while sampling it; the write goes to the other texture of the pair");
    }

    private static boolean modifiesInPlace(List<AvelGraphAccess> accesses, String resource) {
        for (AvelGraphAccess access : accesses) {
            if (access.resource().equals(resource) && access.age() == 0 && access.usage().writes() && access.usage().reads()) return true;
        }
        return false;
    }

    /** Reports whether a usage replaces contents, so that a paired resource can take it on the other texture. */
    static boolean replaces(AvelGraphUsage usage) {
        return usage.writes() && !usage.reads();
    }

    static boolean writesNow(List<AvelGraphAccess> accesses, String resource) {
        for (AvelGraphAccess access : accesses) {
            if (access.resource().equals(resource) && access.age() == 0 && access.usage().writes()) return true;
        }
        return false;
    }

    static boolean blendsInto(AvelGraphWork work, String resource) {
        if (work instanceof AvelGraphWork.SceneDraw draw) {
            for (AvelGraphSubDraw subDraw : draw.subDraws().values()) {
                if (subDraw.raster().blendFor(resource).isEnabled()) return true;
            }
            return draw.raster().blendFor(resource).isEnabled();
        }
        if (work instanceof AvelGraphWork.Fullscreen fullscreen) return fullscreen.raster().blendFor(resource).isEnabled();
        return false;
    }

    /** Resources the node samples and writes in the same frame; a free node ping-pongs each of them. */
    static Set<String> feedback(AvelGraphNode node) {
        Set<String> resources = new HashSet<>();
        for (AvelGraphAccess access : node.accesses()) {
            if (access.usage().isSnapshotRead() && access.age() == 0 && writesNow(node.accesses(), access.resource())) resources.add(access.resource());
        }
        return resources;
    }

    private static boolean fits(AvelGraphUsage usage, AvelGraphResource resource) {
        if (!(resource instanceof AvelGraphResource.Texture texture)) return usage.fitsBuffer();
        return texture.isDepth() ? usage.fitsDepth() : usage.fitsColor();
    }

    private static String kindName(AvelGraphResource resource) {
        if (!(resource instanceof AvelGraphResource.Texture texture)) return "buffer";
        return texture.isDepth() ? "depth texture" : "color texture";
    }
}
