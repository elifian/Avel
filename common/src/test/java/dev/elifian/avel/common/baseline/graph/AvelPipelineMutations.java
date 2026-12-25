package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphWork;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** Deliberate defects in an imported pipeline; each returns null when the pipeline has nothing to break. */
final class AvelPipelineMutations {
    private AvelPipelineMutations() {
    }

    static Map<String, UnaryOperator<AvelGraphPipeline>> all() {
        Map<String, UnaryOperator<AvelGraphPipeline>> mutations = new LinkedHashMap<>();
        mutations.put("remove a Mipmaps node", AvelPipelineMutations::removeMipmaps);
        mutations.put("drop an explicit flip", AvelPipelineMutations::dropFlip);
        mutations.put("swap two dependent fullscreen nodes", AvelPipelineMutations::swapDependent);
        mutations.put("write the current side instead of the other", AvelPipelineMutations::writeCurrentSide);
        mutations.put("read the previous frame instead of the current side", AvelPipelineMutations::readOtherSide);
        mutations.put("drop a clear", AvelPipelineMutations::dropClear);
        mutations.put("change a clear value", AvelPipelineMutations::changeClearValue);
        mutations.put("change a resource scale", AvelPipelineMutations::changeScale);
        mutations.put("swap two attachments", AvelPipelineMutations::swapAttachments);
        mutations.put("change one attachment blend", AvelPipelineMutations::changeBlend);
        mutations.put("remove the copy to depthtex1", AvelPipelineMutations::removeDepthCopy);
        mutations.put("history resource becomes transient", AvelPipelineMutations::dropHistory);
        mutations.put("remove a storage access", AvelPipelineMutations::removeStorageAccess);
        mutations.put("halve one dispatch", AvelPipelineMutations::halveDispatch);
        return mutations;
    }

    private static int find(AvelGraphPipeline pipeline, Predicate<AvelGraphNode> predicate) {
        for (int i = 0; i < pipeline.nodes().size(); i++) {
            if (predicate.test(pipeline.nodes().get(i))) return i;
        }
        return -1;
    }

    private static AvelGraphPipeline replace(AvelGraphPipeline pipeline, int index, AvelGraphNode node) {
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.set(index, node);
        return pipeline.withNodes(nodes);
    }

    static AvelGraphPipeline halveDispatchOf(AvelGraphPipeline pipeline) {
        return halveDispatch(pipeline);
    }

    static AvelGraphPipeline removeStorageAccessOf(AvelGraphPipeline pipeline) {
        return removeStorageAccess(pipeline);
    }

    private static AvelGraphPipeline removeMipmaps(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.work() instanceof AvelGraphWork.Mipmaps);
        if (index < 0) return null;
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.remove(index);
        return pipeline.withNodes(nodes);
    }

    private static AvelGraphPipeline dropFlip(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.pin() instanceof AvelGraphPin.Classic classic && !classic.flipsAfter().isEmpty() && node.work() instanceof AvelGraphWork.Fullscreen);
        if (index < 0) return null;
        AvelGraphNode node = pipeline.nodes().get(index);
        return replace(pipeline, index, node.withPin(new AvelGraphPin.Classic(List.of(), ((AvelGraphPin.Classic) node.pin()).writesAlternate())));
    }

    private static boolean dependsOn(AvelGraphNode later, AvelGraphNode earlier) {
        for (AvelGraphAccess write : earlier.accesses()) {
            if (!write.usage().writes()) continue;
            for (AvelGraphAccess read : later.accesses()) {
                if (read.usage().reads() && read.resource().equals(write.resource())) return true;
            }
        }
        return false;
    }

    private static AvelGraphPipeline swapDependent(AvelGraphPipeline pipeline) {
        List<AvelGraphNode> nodes = pipeline.nodes();
        for (int i = 0; i + 1 < nodes.size(); i++) {
            if (!(nodes.get(i).work() instanceof AvelGraphWork.Fullscreen) || !(nodes.get(i + 1).work() instanceof AvelGraphWork.Fullscreen)) continue;
            if (!dependsOn(nodes.get(i + 1), nodes.get(i))) continue;
            List<AvelGraphNode> swapped = new ArrayList<>(nodes);
            swapped.set(i, nodes.get(i + 1));
            swapped.set(i + 1, nodes.get(i));
            return pipeline.withNodes(swapped);
        }
        return null;
    }

    private static AvelGraphPipeline writeCurrentSide(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.pin() instanceof AvelGraphPin.Classic classic && classic.writesAlternate() && node.work() instanceof AvelGraphWork.Fullscreen);
        if (index < 0) return null;
        AvelGraphNode node = pipeline.nodes().get(index);
        return replace(pipeline, index, node.withPin(new AvelGraphPin.Classic(((AvelGraphPin.Classic) node.pin()).flipsAfter(), false)));
    }

    private static AvelGraphPipeline readOtherSide(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.work() instanceof AvelGraphWork.Fullscreen && node.accesses().stream().anyMatch(access -> access.usage() == AvelGraphUsage.SAMPLED && access.resource().startsWith("colortex")));
        if (index < 0) return null;
        AvelGraphNode node = pipeline.nodes().get(index);
        List<AvelGraphAccess> accesses = new ArrayList<>();
        boolean isDone = false;
        for (AvelGraphAccess access : node.accesses()) {
            boolean isTarget = !isDone && access.usage() == AvelGraphUsage.SAMPLED && access.resource().startsWith("colortex");
            accesses.add(isTarget ? AvelGraphAccess.previous(access.resource(), 1) : access);
            isDone |= isTarget;
        }
        return replace(pipeline, index, node.withAccesses(accesses));
    }

    private static AvelGraphPipeline withTexture(AvelGraphPipeline pipeline, Predicate<AvelGraphResource.Texture> predicate, UnaryOperator<AvelGraphResource.Texture> change) {
        List<AvelGraphResource> resources = new ArrayList<>(pipeline.resources());
        for (int i = 0; i < resources.size(); i++) {
            if (resources.get(i) instanceof AvelGraphResource.Texture texture && predicate.test(texture)) {
                resources.set(i, change.apply(texture));
                return pipeline.withResources(resources);
            }
        }
        return null;
    }

    private static AvelGraphResource.Texture copy(AvelGraphResource.Texture texture, AvelGraphSize size, int history, AvelGraphClear clear) {
        return new AvelGraphResource.Texture(texture.id(), texture.origin(), texture.shape(), texture.format(), size, texture.layers(), texture.mipLevels(), history, clear, texture.sampler());
    }

    private static AvelGraphPipeline dropClear(AvelGraphPipeline pipeline) {
        return withTexture(pipeline, texture -> texture.id().startsWith("colortex") && !texture.clear().value().equals(AvelGraphClear.KEEP) && !texture.clear().value().equals(AvelGraphClear.DONT_CARE), texture -> copy(texture, texture.size(), texture.history(), AvelGraphClear.KEEP));
    }

    private static AvelGraphPipeline changeClearValue(AvelGraphPipeline pipeline) {
        return withTexture(pipeline, texture -> texture.id().startsWith("colortex") && (texture.clear().value() instanceof AvelGraphClear.Fog || texture.clear().value() instanceof AvelGraphClear.Color), texture -> copy(texture, texture.size(), texture.history(), new AvelGraphClear.Color(0.25f, 0.5f, 0.75f, 1.0f)));
    }

    private static AvelGraphPipeline changeScale(AvelGraphPipeline pipeline) {
        return withTexture(pipeline, texture -> texture.id().startsWith("colortex") && texture.size() instanceof AvelGraphSize.Render, texture -> copy(texture, new AvelGraphSize.Scaled(0.5f, 0.5f), texture.history(), texture.clear()));
    }

    private static AvelGraphPipeline dropHistory(AvelGraphPipeline pipeline) {
        return withTexture(pipeline, texture -> texture.history() > 0, texture -> copy(texture, texture.size(), 0, texture.clear()));
    }

    private static AvelGraphPipeline swapAttachments(AvelGraphPipeline pipeline) {
        for (int index = 0; index < pipeline.nodes().size(); index++) {
            AvelGraphNode node = pipeline.nodes().get(index);
            if (!(node.work() instanceof AvelGraphWork.Fullscreen)) continue;
            List<Integer> positions = new ArrayList<>();
            for (int i = 0; i < node.accesses().size(); i++) {
                if (node.accesses().get(i).usage() == AvelGraphUsage.COLOR_ATTACHMENT) positions.add(i);
            }
            if (positions.size() < 2) continue;
            List<AvelGraphAccess> accesses = new ArrayList<>(node.accesses());
            accesses.set(positions.get(0), node.accesses().get(positions.get(1)));
            accesses.set(positions.get(1), node.accesses().get(positions.get(0)));
            return replace(pipeline, index, node.withAccesses(accesses));
        }
        return null;
    }

    private static AvelGraphPipeline changeBlend(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.work() instanceof AvelGraphWork.Fullscreen && node.accesses().stream().anyMatch(access -> access.usage() == AvelGraphUsage.COLOR_ATTACHMENT));
        if (index < 0) return null;
        AvelGraphNode node = pipeline.nodes().get(index);
        AvelGraphWork.Fullscreen work = (AvelGraphWork.Fullscreen) node.work();
        String target = node.accesses().stream().filter(access -> access.usage() == AvelGraphUsage.COLOR_ATTACHMENT).findFirst().get().resource();
        Map<String, AvelGraphBlend> byResource = new HashMap<>(work.raster().blendByResource());
        byResource.put(target, work.raster().blendFor(target).equals(AvelGraphBlend.ADD) ? AvelGraphBlend.ALPHA : AvelGraphBlend.ADD);
        AvelGraphRaster raster = new AvelGraphRaster(work.raster().blend(), byResource, work.raster().depthTest());
        return replace(pipeline, index, node.withWork(new AvelGraphWork.Fullscreen(work.shader(), raster, work.viewport(), work.isWindowed())));
    }

    private static AvelGraphPipeline removeDepthCopy(AvelGraphPipeline pipeline) {
        int index = pipeline.nodeIndex("copy:depthtex1");
        if (index < 0) return null;
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.remove(index);
        return pipeline.withNodes(nodes);
    }

    private static AvelGraphPipeline removeStorageAccess(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.accesses().stream().anyMatch(access -> access.usage().writes() && access.usage().name().startsWith("STORAGE")));
        if (index < 0) return null;
        AvelGraphNode node = pipeline.nodes().get(index);
        List<AvelGraphAccess> accesses = new ArrayList<>(node.accesses());
        accesses.removeIf(access -> access.usage().writes() && access.usage().name().startsWith("STORAGE"));
        return replace(pipeline, index, node.withAccesses(accesses));
    }

    private static AvelGraphPipeline halveDispatch(AvelGraphPipeline pipeline) {
        int index = find(pipeline, node -> node.work() instanceof AvelGraphWork.Compute compute && (compute.dispatch() instanceof AvelGraphDispatch.Scaled || compute.dispatch() instanceof AvelGraphDispatch.Groups groups && (groups.x() > 1 || groups.y() > 1)));
        if (index < 0) return null;
        AvelGraphNode node = pipeline.nodes().get(index);
        AvelGraphWork.Compute compute = (AvelGraphWork.Compute) node.work();
        AvelGraphDispatch dispatch = compute.dispatch() instanceof AvelGraphDispatch.Scaled scaled ? new AvelGraphDispatch.Scaled(scaled.x() / 2, scaled.y() / 2) : halfGroups((AvelGraphDispatch.Groups) compute.dispatch());
        return replace(pipeline, index, node.withWork(new AvelGraphWork.Compute(compute.shader(), dispatch)));
    }

    private static AvelGraphDispatch halfGroups(AvelGraphDispatch.Groups groups) {
        return new AvelGraphDispatch.Groups(Math.max(1, groups.x() / 2), Math.max(1, groups.y() / 2), groups.z());
    }
}
