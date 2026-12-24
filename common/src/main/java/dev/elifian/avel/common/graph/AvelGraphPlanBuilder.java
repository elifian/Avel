package dev.elifian.avel.common.graph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Turns a schedule into a frame plan: residency, ping-pong sides, clears, aliasing, barriers and attachment actions. */
final class AvelGraphPlanBuilder {
    private final AvelGraphPipeline pipeline;
    private final String dimension;
    private final List<AvelGraphNode> nodes;
    private final List<AvelGraphCondition> conditions;
    private final List<AvelGraphScheduler.Span> segments;
    private final List<AvelGraphResource> resources = new ArrayList<>();
    private final Map<String, Integer> resourceIndex = new HashMap<>();
    private final List<List<AvelPlanAccess>> accesses = new ArrayList<>();
    private final List<List<Integer>> flipsAfter = new ArrayList<>();
    private final List<List<Integer>> clearsAt = new ArrayList<>();
    private final List<AvelGraphResource> allocations = new ArrayList<>();
    private final List<List<String>> textureOwners = new ArrayList<>();
    private final List<List<Integer>> texturesOf = new ArrayList<>();
    private boolean[] isPaired;
    private AvelPlanResource.Residency[] residencies;
    private int[] firstUse;
    private int[] lastUse;
    /** Position from which a resource needs its memory: its clear step, or its first use. */
    private int[] liveFrom;
    /** Position whose attachment load clears the resource, or -1. */
    private int[] clearFoldedAt;

    /** Barrier-relevant access of a step; conditional when the step may be skipped or draw nothing at runtime. */
    private record Event(int step, AvelPlanAccess access, boolean isConditional) {
    }

    private record Barriers(List<List<AvelPlanBarrier>> steps, List<List<AvelPlanBarrier>> segments) {
    }

    private record ClearGroup(AvelGraphSize size, AvelGraphResource.Shape shape, int layers) {
    }

    AvelGraphPlanBuilder(AvelGraphPipeline pipeline, String dimension, AvelGraphScheduler.Schedule schedule) {
        this.pipeline = pipeline;
        this.dimension = dimension;
        this.nodes = schedule.nodes();
        this.conditions = schedule.conditions();
        this.segments = schedule.segments();
    }

    AvelFramePlan build() {
        collectResources();
        pairResources();
        collectAccesses();
        extendOverSegments();
        assignResidency();
        placeClears();
        allocateTextures();
        return assemble();
    }

    private void collectResources() {
        Set<String> used = new HashSet<>();
        for (AvelGraphNode node : this.nodes) {
            for (AvelGraphAccess access : node.accesses()) used.add(access.resource());
            if (node.pin() instanceof AvelGraphPin.Classic classic) used.addAll(classic.flipsAfter());
        }
        for (AvelGraphResource resource : this.pipeline.resources()) {
            if (!used.contains(resource.id())) continue;
            this.resourceIndex.put(resource.id(), this.resources.size());
            this.resources.add(resource);
        }
    }

    private void pairResources() {
        this.isPaired = new boolean[this.resources.size()];
        for (AvelGraphNode node : this.nodes) {
            if (!(node.pin() instanceof AvelGraphPin.Classic classic)) {
                for (String resource : AvelGraphValidator.feedback(node)) this.isPaired[this.resourceIndex.get(resource)] = true;
                continue;
            }
            for (String resource : classic.flipsAfter()) this.isPaired[this.resourceIndex.get(resource)] = true;
            if (!classic.writesAlternate()) continue;
            // Classic writes go to the texture not being read even when nothing flips it, exactly like imported packs.
            for (AvelGraphAccess access : node.accesses()) {
                AvelGraphResource resource = this.pipeline.resource(access.resource());
                boolean canPair = resource instanceof AvelGraphResource.Texture && resource.origin() == AvelGraphResource.Origin.GRAPH && resource.history() == 0;
                if (canPair && access.age() == 0 && AvelGraphValidator.replaces(access.usage())) this.isPaired[this.resourceIndex.get(access.resource())] = true;
            }
        }
    }

    private void collectAccesses() {
        this.firstUse = new int[this.resources.size()];
        this.lastUse = new int[this.resources.size()];
        Arrays.fill(this.firstUse, Integer.MAX_VALUE);
        Arrays.fill(this.lastUse, -1);
        boolean[] hasMips = new boolean[this.resources.size()];
        for (int position = 0; position < this.nodes.size(); position++) {
            AvelGraphNode node = this.nodes.get(position);
            AvelGraphPin.Classic classic = node.pin() instanceof AvelGraphPin.Classic pinned ? pinned : null;
            Set<String> feedback = classic == null ? AvelGraphValidator.feedback(node) : Set.of();
            List<AvelPlanAccess> nodeAccesses = new ArrayList<>();
            for (AvelGraphAccess access : node.accesses()) {
                int resource = this.resourceIndex.get(access.resource());
                boolean writesNext = classic != null ? classic.writesAlternate() : feedback.contains(access.resource());
                boolean isNext = writesNext && this.isPaired[resource] && access.age() == 0 && AvelGraphValidator.replaces(access.usage());
                nodeAccesses.add(new AvelPlanAccess(resource, access.usage(), access.age(), isNext ? AvelPlanAccess.Side.NEXT : AvelPlanAccess.Side.CURRENT, access.age() == 0 && hasMips[resource], access.binding()));
                use(resource, position);
            }
            this.accesses.add(nodeAccesses);
            List<String> after = classic != null ? classic.flipsAfter() : feedback.stream().sorted(Comparator.comparingInt(this.resourceIndex::get)).toList();
            List<Integer> flips = indices(after, position);
            this.flipsAfter.add(flips);
            for (AvelPlanAccess access : nodeAccesses) {
                if (access.usage().writes() && access.side() == AvelPlanAccess.Side.CURRENT) hasMips[access.resource()] = access.usage() == AvelGraphUsage.MIPMAP;
            }
            for (int flipped : flips) hasMips[flipped] = false;
        }
    }

    private List<Integer> indices(List<String> ids, int position) {
        List<Integer> indices = new ArrayList<>();
        for (String id : ids) {
            int resource = this.resourceIndex.get(id);
            indices.add(resource);
            use(resource, position);
        }
        return indices;
    }

    /** The host interleaves the batches of a segment's members, so whatever one member uses lives through the whole segment. */
    private void extendOverSegments() {
        for (AvelGraphScheduler.Span segment : this.segments) {
            for (int position = segment.first(); position < segment.end(); position++) {
                for (AvelPlanAccess access : this.accesses.get(position)) {
                    use(access.resource(), segment.first());
                    use(access.resource(), segment.end() - 1);
                }
            }
        }
    }

    private void use(int resource, int position) {
        this.firstUse[resource] = Math.min(this.firstUse[resource], position);
        this.lastUse[resource] = Math.max(this.lastUse[resource], position);
    }

    private void assignResidency() {
        this.residencies = new AvelPlanResource.Residency[this.resources.size()];
        for (int i = 0; i < this.resources.size(); i++) {
            AvelGraphResource resource = this.resources.get(i);
            if (resource.origin() == AvelGraphResource.Origin.HOST) this.residencies[i] = AvelPlanResource.Residency.HOST;
            else if (this.isPaired[i]) this.residencies[i] = AvelPlanResource.Residency.PAIR;
            else if (resource.history() > 0) this.residencies[i] = AvelPlanResource.Residency.HISTORY;
            else this.residencies[i] = AvelPlanResource.Residency.SINGLE;
        }
    }

    /** Transient resources share memory: single textures whose contents die with the frame. */
    private boolean isAliasable(int resource) {
        return this.residencies[resource] == AvelPlanResource.Residency.SINGLE && !this.resources.get(resource).isPersistent();
    }

    /**
     * Folds a clear into the first use when that is a fullscreen node that always runs and only attaches the resource;
     * otherwise owned resources clear at frame start, before any flip, and aliased ones right before their first use,
     * which for a segment member is the start of the segment. Scene draws never clear: they run as any number of
     * batches, so a folded clear would be lost with none and repeated with several.
     */
    private void placeClears() {
        this.clearFoldedAt = new int[this.resources.size()];
        Arrays.fill(this.clearFoldedAt, -1);
        this.liveFrom = this.firstUse.clone();
        for (int i = 0; i < this.nodes.size(); i++) this.clearsAt.add(new ArrayList<>());
        for (int resource = 0; resource < this.resources.size(); resource++) {
            AvelGraphClear clear = this.resources.get(resource).clear().value();
            boolean clears = clear instanceof AvelGraphClear.Color || clear instanceof AvelGraphClear.Depth || clear instanceof AvelGraphClear.Fog;
            if (!clears || this.residencies[resource] == AvelPlanResource.Residency.HOST) continue;
            int first = this.firstUse[resource];
            if (isConditionalClear(resource)) {
                this.clearsAt.get(outsideSegment(first)).add(resource);
                continue;
            }
            if (foldsClear(resource, first)) {
                this.clearFoldedAt[resource] = first;
                continue;
            }
            int position = isAliasable(resource) ? outsideSegment(first) : 0;
            this.clearsAt.get(position).add(resource);
            this.liveFrom[resource] = position;
        }
    }

    private boolean isConditionalClear(int resource) {
        return this.resources.get(resource).clear() instanceof AvelGraphClear.When;
    }

    private boolean foldsClear(int resource, int position) {
        if (this.isPaired[resource] || !(this.nodes.get(position).work() instanceof AvelGraphWork.Fullscreen)) return false;
        if (!(this.conditions.get(position) instanceof AvelGraphCondition.Always)) return false;
        boolean isAttached = false;
        for (AvelPlanAccess access : this.accesses.get(position)) {
            if (access.resource() != resource) continue;
            if (access.usage() != AvelGraphUsage.COLOR_ATTACHMENT && access.usage() != AvelGraphUsage.DEPTH_ATTACHMENT) return false;
            isAttached = true;
        }
        return isAttached;
    }

    private int outsideSegment(int position) {
        for (AvelGraphScheduler.Span segment : this.segments) {
            if (segment.first() < position && position < segment.end()) return segment.first();
        }
        return position;
    }

    /** Owned resources get their own textures; aliasable ones take the first equal texture free since before they need it. */
    private void allocateTextures() {
        List<Integer> aliasable = new ArrayList<>();
        for (int resource = 0; resource < this.resources.size(); resource++) {
            List<Integer> textures = new ArrayList<>();
            this.texturesOf.add(textures);
            AvelGraphResource definition = this.resources.get(resource);
            int count = switch (this.residencies[resource]) {
                case HOST -> 0;
                case PAIR -> 2;
                case HISTORY -> definition.history() + 1;
                case SINGLE -> isAliasable(resource) ? 0 : 1;
            };
            for (int i = 0; i < count; i++) textures.add(newTexture(definition));
            if (isAliasable(resource)) aliasable.add(resource);
        }
        aliasable.sort(Comparator.<Integer>comparingInt(resource -> this.liveFrom[resource]).thenComparingInt(resource -> resource));
        List<Integer> slotTextures = new ArrayList<>();
        List<Integer> slotEnds = new ArrayList<>();
        for (int resource : aliasable) {
            AvelGraphResource definition = this.resources.get(resource);
            int slot = -1;
            for (int i = 0; i < slotTextures.size() && slot < 0; i++) {
                if (slotEnds.get(i) < this.liveFrom[resource] && this.allocations.get(slotTextures.get(i)).equals(definition.allocation())) slot = i;
            }
            if (slot < 0) {
                slot = slotTextures.size();
                slotTextures.add(newTexture(definition));
                slotEnds.add(-1);
            } else {
                this.textureOwners.get(slotTextures.get(slot)).add(definition.id());
            }
            this.texturesOf.get(resource).add(slotTextures.get(slot));
            slotEnds.set(slot, this.lastUse[resource]);
        }
    }

    private int newTexture(AvelGraphResource definition) {
        this.allocations.add(definition.allocation());
        this.textureOwners.add(new ArrayList<>(List.of(definition.id())));
        return this.allocations.size() - 1;
    }

    private AvelFramePlan assemble() {
        List<List<Integer>> stepClears = new ArrayList<>();
        int[] nodeStep = new int[this.nodes.size()];
        int[] positionStep = new int[this.nodes.size() + 1];
        for (int position = 0; position < this.nodes.size(); position++) {
            positionStep[position] = stepClears.size();
            stepClears.addAll(groupClears(this.clearsAt.get(position)));
            nodeStep[position] = stepClears.size();
            stepClears.add(null);
        }
        positionStep[this.nodes.size()] = stepClears.size();
        List<AvelGraphScheduler.Span> stepRanges = new ArrayList<>();
        for (AvelGraphScheduler.Span segment : this.segments) {
            if (segment.isEmpty()) stepRanges.add(new AvelGraphScheduler.Span(positionStep[segment.first()], positionStep[segment.first()]));
            else stepRanges.add(new AvelGraphScheduler.Span(nodeStep[segment.first()], nodeStep[segment.end() - 1] + 1));
        }
        Barriers barriers = computeBarriers(stepClears, nodeStep, stepRanges);
        Map<String, Integer> flags = new LinkedHashMap<>();
        List<AvelGraphParameter> liveParameters = new ArrayList<>();
        Map<String, Integer> liveIndex = new HashMap<>();
        for (AvelGraphParameter parameter : this.pipeline.parameters()) {
            if (!parameter.isLive()) continue;
            liveIndex.put(parameter.id(), liveParameters.size());
            liveParameters.add(parameter);
        }
        List<AvelPlanStep> steps = new ArrayList<>();
        int position = 0;
        for (int step = 0; step < stepClears.size(); step++) {
            if (stepClears.get(step) != null) {
                List<Integer> cleared = stepClears.get(step);
                AvelGraphClear clear = this.resources.get(cleared.get(0)).clear();
                AvelGraphCondition clearCondition = clear instanceof AvelGraphClear.When when ? when.condition() : AvelGraphCondition.ALWAYS;
                steps.add(new AvelPlanStep.Clear(cleared, compileCondition(clearCondition, flags, liveIndex), barriers.steps().get(step)));
                continue;
            }
            AvelPlanCondition condition = compileCondition(this.conditions.get(position), flags, liveIndex);
            steps.add(new AvelPlanStep.Run(this.nodes.get(position), condition, this.accesses.get(position), attachments(position), barriers.steps().get(step), this.flipsAfter.get(position)));
            position++;
        }
        List<AvelPlanSegment> stepSegments = new ArrayList<>();
        for (int i = 0; i < stepRanges.size(); i++) stepSegments.add(new AvelPlanSegment(stepRanges.get(i).first(), stepRanges.get(i).end(), barriers.segments().get(i)));
        List<AvelPlanResource> planResources = new ArrayList<>();
        for (int i = 0; i < this.resources.size(); i++) planResources.add(new AvelPlanResource(this.resources.get(i).id(), this.resources.get(i), this.residencies[i], this.texturesOf.get(i)));
        List<AvelPlanTexture> textures = new ArrayList<>();
        for (int i = 0; i < this.allocations.size(); i++) textures.add(new AvelPlanTexture(this.allocations.get(i), this.textureOwners.get(i)));
        return new AvelFramePlan(this.dimension, steps, planResources, textures, stepSegments, List.copyOf(flags.keySet()), liveParameters);
    }

    /** Merges color clears of equal size and shape, up to the attachment limit; depth textures and buffers clear alone. */
    private List<List<Integer>> groupClears(List<Integer> cleared) {
        List<List<Integer>> groups = new ArrayList<>();
        Map<ClearGroup, List<Integer>> open = new HashMap<>();
        for (int resource : cleared) {
            if (!(this.resources.get(resource) instanceof AvelGraphResource.Texture texture) || texture.isDepth() || isConditionalClear(resource)) {
                groups.add(List.of(resource));
                continue;
            }
            ClearGroup key = new ClearGroup(texture.size(), texture.shape(), texture.layers());
            List<Integer> group = open.get(key);
            if (group == null || group.size() == AvelGraphValidator.MAX_COLOR_ATTACHMENTS) {
                group = new ArrayList<>();
                open.put(key, group);
                groups.add(group);
            }
            group.add(resource);
        }
        return groups;
    }

    /**
     * Tracks each physical texture of an aliased resource and each logical resource otherwise, around the frame: an
     * access needs a barrier against every earlier access that may have run last, walking back through conditional
     * steps and scene draws, which may issue no batch, to the first unconditional one and into the previous frame. All
     * accesses of that last step count, since a step may sample and write the same texture.
     * Within a segment, members don't synchronize with each other except for snapshot reads; their barriers against
     * everything outside move to the segment.
     */
    private Barriers computeBarriers(List<List<Integer>> stepClears, int[] nodeStep, List<AvelGraphScheduler.Span> stepRanges) {
        Map<Integer, List<Event>> events = new LinkedHashMap<>();
        for (int step = 0; step < stepClears.size(); step++) {
            List<Integer> cleared = stepClears.get(step);
            if (cleared == null) continue;
            for (int resource : cleared) events.computeIfAbsent(trackingUnit(resource), key -> new ArrayList<>()).add(new Event(step, new AvelPlanAccess(resource, AvelGraphUsage.COPY_TARGET, 0, AvelPlanAccess.Side.CURRENT, false, this.resources.get(resource).id()), false));
        }
        for (int position = 0; position < this.nodes.size(); position++) {
            boolean isConditional = !(this.conditions.get(position) instanceof AvelGraphCondition.Always) || this.nodes.get(position).work() instanceof AvelGraphWork.SceneDraw;
            for (AvelPlanAccess access : this.accesses.get(position)) events.computeIfAbsent(trackingUnit(access.resource()), key -> new ArrayList<>()).add(new Event(nodeStep[position], access, isConditional));
        }
        int[] segmentOfStep = new int[stepClears.size()];
        Arrays.fill(segmentOfStep, -1);
        for (int segment = 0; segment < stepRanges.size(); segment++) {
            for (int step = stepRanges.get(segment).first(); step < stepRanges.get(segment).end(); step++) segmentOfStep[step] = segment;
        }
        Barriers barriers = new Barriers(new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < stepClears.size(); i++) barriers.steps().add(new ArrayList<>());
        for (int i = 0; i < stepRanges.size(); i++) barriers.segments().add(new ArrayList<>());
        for (List<Event> unitEvents : events.values()) {
            unitEvents.sort(Comparator.comparingInt(Event::step));
            for (int i = 0; i < unitEvents.size(); i++) addBarrier(unitEvents, i, segmentOfStep, barriers);
        }
        return barriers;
    }

    private void addBarrier(List<Event> unitEvents, int index, int[] segmentOfStep, Barriers barriers) {
        Event current = unitEvents.get(index);
        int segment = segmentOfStep[current.step()];
        boolean isSnapshotRead = current.access().usage().isSnapshotRead();
        int sources = 0;
        int snapshotSources = 0;
        boolean isHandoff = false;
        int lastStep = -1;
        for (int distance = 1; distance <= unitEvents.size(); distance++) {
            boolean isPreviousFrame = index - distance < 0;
            Event previous = unitEvents.get(Math.floorMod(index - distance, unitEvents.size()));
            if (!isPreviousFrame && previous.step() == current.step()) continue;
            if (lastStep >= 0 && previous.step() != lastStep) break;
            if (segment >= 0 && !isPreviousFrame && segmentOfStep[previous.step()] == segment) {
                if (isSnapshotRead && previous.access().usage().writes()) snapshotSources |= previous.access().usage().mask();
                continue;
            }
            if (AvelGraphUsage.needsBarrier(previous.access().usage(), current.access().usage())) {
                sources |= previous.access().usage().mask();
                isHandoff |= previous.access().resource() != current.access().resource();
            }
            if (!previous.isConditional()) lastStep = previous.step();
        }
        if (snapshotSources != 0) merge(barriers.steps().get(current.step()), new AvelPlanBarrier(current.access(), snapshotSources, false));
        if (sources == 0) return;
        List<AvelPlanBarrier> target = segment >= 0 ? barriers.segments().get(segment) : barriers.steps().get(current.step());
        merge(target, new AvelPlanBarrier(current.access(), sources, isHandoff));
    }

    /** Adds barrier, joining it with a barrier for the same access already there. */
    private static void merge(List<AvelPlanBarrier> barriers, AvelPlanBarrier barrier) {
        for (int i = 0; i < barriers.size(); i++) {
            AvelPlanBarrier existing = barriers.get(i);
            if (!existing.access().equals(barrier.access())) continue;
            barriers.set(i, new AvelPlanBarrier(barrier.access(), existing.sourceUsages() | barrier.sourceUsages(), existing.isAliasHandoff() || barrier.isAliasHandoff()));
            return;
        }
        barriers.add(barrier);
    }

    private int trackingUnit(int resource) {
        return isAliasable(resource) ? this.texturesOf.get(resource).get(0) : -1 - resource;
    }

    private List<AvelPlanAttachment> attachments(int position) {
        AvelGraphNode node = this.nodes.get(position);
        List<AvelPlanAttachment> attachments = new ArrayList<>();
        List<AvelPlanAccess> nodeAccesses = this.accesses.get(position);
        for (int i = 0; i < nodeAccesses.size(); i++) {
            AvelPlanAccess access = nodeAccesses.get(i);
            if (!access.usage().isAttachment()) continue;
            int resource = access.resource();
            AvelGraphResource definition = this.resources.get(resource);
            AvelPlanAttachment.Load load = AvelPlanAttachment.Load.LOAD;
            if (this.clearFoldedAt[resource] == position) load = AvelPlanAttachment.Load.CLEAR;
            else if (definition.clear() instanceof AvelGraphClear.DontCare && this.firstUse[resource] == position && !this.isPaired[resource] && AvelGraphCompiler.covers(node, this.conditions.get(position), node.accesses().get(i))) load = AvelPlanAttachment.Load.DONT_CARE;
            // Each batch of a scene draw loads what the batch before it stored.
            boolean isKept = node.work() instanceof AvelGraphWork.SceneDraw || this.lastUse[resource] > position || definition.isPersistent() || this.isPaired[resource];
            AvelPlanAttachment.Store store = isKept ? AvelPlanAttachment.Store.STORE : AvelPlanAttachment.Store.DONT_CARE;
            AvelGraphBlend blend = access.usage() == AvelGraphUsage.COLOR_ATTACHMENT ? blendOf(node.work(), definition.id()) : AvelGraphBlend.OFF;
            attachments.add(new AvelPlanAttachment(access, load, store, blend));
        }
        return attachments;
    }

    /** An external effect sets its own raster state inside the pass it opens on its attachments. */
    private static AvelGraphBlend blendOf(AvelGraphWork work, String resource) {
        if (work instanceof AvelGraphWork.SceneDraw draw) return draw.raster().blendFor(resource);
        if (work instanceof AvelGraphWork.Fullscreen fullscreen) return fullscreen.raster().blendFor(resource);
        return AvelGraphBlend.OFF;
    }

    private static AvelPlanCondition compileCondition(AvelGraphCondition condition, Map<String, Integer> flags, Map<String, Integer> liveIndex) {
        if (condition instanceof AvelGraphCondition.Always) return AvelPlanCondition.ALWAYS;
        if (condition instanceof AvelGraphCondition.Flag flag) return new AvelPlanCondition.Flag(flags.computeIfAbsent(flag.name(), name -> flags.size()));
        if (condition instanceof AvelGraphCondition.Parameter parameter) return new AvelPlanCondition.Parameter(liveIndex.get(parameter.id()));
        if (condition instanceof AvelGraphCondition.Not not) return new AvelPlanCondition.Not(compileCondition(not.operand(), flags, liveIndex));
        List<AvelGraphCondition> operands;
        if (condition instanceof AvelGraphCondition.All all) operands = all.operands();
        else if (condition instanceof AvelGraphCondition.Any any) operands = any.operands();
        else throw new IllegalStateException("condition left after folding: " + condition);
        List<AvelPlanCondition> compiled = new ArrayList<>();
        for (AvelGraphCondition operand : operands) compiled.add(compileCondition(operand, flags, liveIndex));
        return condition instanceof AvelGraphCondition.All ? new AvelPlanCondition.All(compiled) : new AvelPlanCondition.Any(compiled);
    }
}
