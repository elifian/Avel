package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.glsl.directive.AvelProgramDirectives;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One frame of today's classic runtime ({@code AvelFrameScheduler}, {@code AvelPassChains}, {@code AvelFullscreenPass},
 * {@code AvelShadowPass}, {@code AvelTargets}) as a trace of events, written from that code: which pack program runs
 * when, which side of a color buffer it reads and writes, what it clears, when the buffers flip. Geometry classes are
 * all present each frame, in the order the host phases draw them.
 */
final class AvelReferenceFrame {
    private static final int COLOR_BUFFERS = AvelReferenceFacts.COLOR_BUFFERS;
    private static final int SHADOW_COLOR_BUFFERS = AvelReferenceFacts.SHADOW_COLOR_BUFFERS;
    /** A color buffer a compute program writes as an image. The recorded frame lost these writes; Iris makes them. */
    private static final Pattern COLOR_IMAGE = Pattern.compile("uniform\\s+image2D\\s+colorimg(\\d+)");
    private static final String HOST_BLEND = "HOST";
    private static final String OFF_BLEND = "OFF";
    private static final List<AvelProgramKind> SHADOW_KINDS = List.of(AvelProgramKind.SHADOW, AvelProgramKind.SHADOW_SOLID, AvelProgramKind.SHADOW_CUTOUT, AvelProgramKind.SHADOW_WATER);
    private static final List<AvelProgramKind> SHADOW_OPAQUE_KINDS = List.of(AvelProgramKind.SHADOW_SOLID, AvelProgramKind.SHADOW_CUTOUT, AvelProgramKind.SHADOW_ENTITIES, AvelProgramKind.SHADOW_LIGHTNING, AvelProgramKind.SHADOW_BLOCK, AvelProgramKind.SHADOW);
    private static final List<AvelProgramKind> SHADOW_TRANSLUCENT_KINDS = List.of(AvelProgramKind.SHADOW_WATER);
    private static final Map<AvelGraphGeometry, List<AvelProgramKind>> SCENE_KINDS = sceneKinds();

    private final AvelPack pack;
    private final AvelDimension dimension;
    private final AvelReferenceFacts facts;
    private final AvelTrace trace;
    private final AvelFrameSizes sizes;
    private final AvelPassDirectives passes;
    private final boolean[] alternateColor = new boolean[COLOR_BUFFERS];
    private final boolean[] alternateShadowColor = new boolean[SHADOW_COLOR_BUFFERS];
    private final Set<String> sampledDepths = new TreeSet<>();
    private int writtenColorBuffers;
    private boolean isJittered;

    AvelReferenceFrame(AvelPack pack, AvelDimension dimension, AvelReferenceFacts facts, AvelTrace trace, AvelFrameSizes sizes) {
        this.pack = pack;
        this.dimension = dimension;
        this.facts = facts;
        this.trace = trace;
        this.sizes = sizes;
        this.passes = pack.passes();
        collectSampledDepths();
    }

    /** The old runtime's shadow pass condition: shadow.enabled and a program for one of the shadow kinds. */
    boolean hasShadowPass() {
        if (!this.pack.properties().flag("shadow.enabled", true)) return false;
        for (AvelProgramKind kind : SHADOW_KINDS) {
            if (drawProgram(kind) != null) return true;
        }
        return false;
    }

    void frame(boolean isFirst, boolean drawsShadow, boolean redrawsShadow, boolean isJittered) {
        this.isJittered = isJittered;
        this.trace.beginFrame();
        clearFrame();
        if (isFirst) runGroup(AvelProgramKind.SETUP);
        runGroup(AvelProgramKind.BEGIN);
        if (drawsShadow) shadowPass(redrawsShadow);
        runGroup(AvelProgramKind.PREPARE);
        opaqueScene();
        runGroup(AvelProgramKind.DEFERRED);
        translucentScene();
        runGroup(AvelProgramKind.COMPOSITE);
        runFinal();
    }

    private void clearFrame() {
        for (Map.Entry<String, String> image : this.facts.clearedImages().entrySet()) this.trace.clear(image.getKey(), slot(image.getKey()), image.getValue());
        for (int index = 0; index < COLOR_BUFFERS; index++) {
            AvelReferenceFacts.Color color = this.facts.colorSpec(index);
            if (!color.clears()) continue;
            String value = index == 0 && !color.hasExplicitClearColor() ? "fog" : AvelPlanWalker.colorValue(color.clearColor());
            this.trace.clear(AvelIrisGraphImporter.colorTarget(index), colorSlot(index), value);
        }
    }

    private void runGroup(AvelProgramKind kind) {
        this.writtenColorBuffers = 0;
        boolean isShadowComposite = kind == AvelProgramKind.SHADOWCOMP;
        for (int buffer : this.passes.passFlips(kind.fileName() + "_pre", new int[0])) {
            if (isShadowComposite) this.alternateShadowColor[buffer] = !this.alternateShadowColor[buffer];
            else this.alternateColor[buffer] = !this.alternateColor[buffer];
        }
        int lastIndex = kind == AvelProgramKind.FINAL ? 0 : AvelProgramId.MAX_INDEX;
        for (int index = 0; index <= lastIndex; index++) {
            AvelProgramId id = new AvelProgramId(kind, index);
            AvelComputeChain chain = this.pack.computeChain(this.dimension, id);
            List<AvelProgramSource> computes = chain == null ? List.of() : chain.stages();
            AvelProgramSource source = this.pack.program(this.dimension, id);
            AvelProgramSource fullscreen = source == null || source.isCompute() ? null : source;
            if (fullscreen == null && computes.isEmpty()) continue;
            for (AvelProgramSource compute : computes) dispatch(compute, this.sizes.renderWidth(), this.sizes.renderHeight());
            if (fullscreen != null && kind != AvelProgramKind.FINAL) render(fullscreen, isShadowComposite);
        }
    }

    private void runFinal() {
        AvelProgramSource finalProgram = null;
        AvelProgramId id = new AvelProgramId(AvelProgramKind.FINAL, 0);
        AvelComputeChain chain = this.pack.computeChain(this.dimension, id);
        if (chain != null) {
            for (AvelProgramSource compute : chain.stages()) dispatch(compute, this.sizes.renderWidth(), this.sizes.renderHeight());
        }
        AvelProgramSource source = this.pack.program(this.dimension, id);
        if (source != null && !source.isCompute()) finalProgram = source;
        if (finalProgram == null) {
            this.trace.event("COPY", "final").read(AvelIrisGraphImporter.colorTarget(0), colorSlot(0)).write("output", slot("output"), "").end();
            return;
        }
        AvelTrace.Builder event = this.trace.event("PASS", finalProgram.name()).detail("screen");
        readAll(event, this.facts.reads(finalProgram, this.writtenColorBuffers));
        event.attach("output", slot("output"), OFF_BLEND, false).end();
    }

    private void render(AvelProgramSource program, boolean isShadowComposite) {
        String stem = program.name();
        AvelProgramDirectives directives = program.directives();
        if (!isShadowComposite && directives.mipmappedBuffers() != null) {
            for (int buffer : directives.mipmappedBuffers()) {
                String target = AvelIrisGraphImporter.colorTarget(buffer);
                this.trace.event("MIP", stem + ":mipmap:" + target).read(target, colorSlot(buffer)).write(target, colorSlot(buffer), "").end();
            }
        }
        int[] drawBuffers = this.facts.drawBuffers(program);
        AvelPassDirectives.Blend[] attachmentBlends = this.passes.attachmentBlends(stem, drawBuffers);
        AvelPassDirectives.Blend programBlend = this.passes.programBlend(stem, program.id().kind());
        AvelPassDirectives.Scale scale = this.passes.scale(stem);
        AvelTrace.Builder event = this.trace.event("PASS", stem);
        readAll(event, this.facts.reads(program, isShadowComposite ? 0 : this.writtenColorBuffers));
        StringBuilder detail = new StringBuilder();
        for (int attachment = 0; attachment < drawBuffers.length; attachment++) {
            int buffer = drawBuffers[attachment];
            String blend = blend(attachmentBlends == null ? null : attachmentBlends[attachment], programBlend, OFF_BLEND);
            String target = isShadowComposite ? AvelIrisGraphImporter.shadowColor(buffer) : AvelIrisGraphImporter.colorTarget(buffer);
            String slot = isShadowComposite ? shadowColorSlot(buffer, true) : colorSlot(buffer, true);
            event.attach(target, slot, blend, !blend.equals(OFF_BLEND) || scale != null);
            int[] pixels = isShadowComposite ? new int[] {this.sizes.shadow(), this.sizes.shadow()} : this.facts.colorPixels(buffer, this.sizes.renderWidth(), this.sizes.renderHeight());
            detail.append(pixels[0]).append('x').append(pixels[1]).append(' ');
        }
        detail.append(scale == null ? "full" : "viewport(" + scale.scale() + "," + scale.x() + "," + scale.y() + ")");
        event.detail(detail.toString()).end();
        for (int buffer : this.passes.passFlips(stem, drawBuffers)) {
            if (isShadowComposite) {
                this.alternateShadowColor[buffer] = !this.alternateShadowColor[buffer];
            } else {
                this.alternateColor[buffer] = !this.alternateColor[buffer];
                this.writtenColorBuffers |= 1 << buffer;
            }
        }
    }

    private void dispatch(AvelProgramSource compute, int width, int height) {
        dispatch(compute, width, height, false);
    }

    private void dispatch(AvelProgramSource compute, int width, int height, boolean isShadow) {
        AvelTrace.Builder event = this.trace.event("COMPUTE", compute.name());
        for (AvelGraphAccess access : this.facts.reads(compute, isShadow ? 0 : this.writtenColorBuffers)) readWrite(event, access);
        Matcher images = COLOR_IMAGE.matcher(compute.stage(AvelShaderStage.COMPUTE));
        while (images.find()) {
            int buffer = Integer.parseInt(images.group(1));
            event.write(AvelIrisGraphImporter.colorTarget(buffer), colorSlot(buffer), "");
        }
        AvelPassDirectives.IndirectDispatch indirect = this.passes.indirectDispatch(compute.name());
        if (indirect != null && this.passes.bufferObjects().containsKey(indirect.buffer())) {
            String buffer = AvelIrisGraphImporter.bufferObject(indirect.buffer());
            event.read(buffer, slot(buffer)).detail("indirect(" + buffer + "," + indirect.offset() + ")");
        } else {
            event.detail("groups" + AvelWorkGroups.ofDirectives(compute.directives(), width, height));
        }
        event.end();
    }

    private void shadowPass(boolean redraws) {
        AvelProgramId id = new AvelProgramId(AvelProgramKind.SHADOW, 0);
        AvelComputeChain chain = this.pack.computeChain(this.dimension, id);
        if (chain != null) {
            for (AvelProgramSource compute : chain.stages()) dispatch(compute, this.sizes.shadow(), this.sizes.shadow(), true);
        }
        if (redraws) clearShadow();
        shadowCasters("shadow:opaque", SHADOW_OPAQUE_KINDS);
        if (this.sampledDepths.contains("shadowtex1")) {
            this.trace.event("COPY", "copy:shadowtex1").read("shadowtex0", slot("shadowtex0")).write("shadowtex1", slot("shadowtex1"), "").end();
        }
        shadowCasters("shadow:translucent", SHADOW_TRANSLUCENT_KINDS);
        finishShadow();
        runGroup(AvelProgramKind.SHADOWCOMP);
    }

    private void clearShadow() {
        this.trace.clear("shadowtex0", slot("shadowtex0"), "depth(1.0)");
        for (int index = 0; index < SHADOW_COLOR_BUFFERS; index++) {
            AvelReferenceFacts.Shadow shadow = this.facts.shadowSpec();
            if (shadow.colorClears()[index]) this.trace.clear(AvelIrisGraphImporter.shadowColor(index), shadowColorSlot(index, false), AvelPlanWalker.colorValue(shadow.colorClearColors()[index]));
        }
    }

    private void shadowCasters(String name, List<AvelProgramKind> kinds) {
        AvelTrace.Builder event = null;
        List<String> attachments = new ArrayList<>();
        for (AvelProgramKind kind : kinds) {
            AvelProgramSource program = drawProgram(kind);
            if (program == null) continue;
            if (event == null) event = this.trace.event("SCENE", name);
            readAll(event, this.facts.reads(program, 0));
            for (int buffer : this.facts.drawBuffers(program)) {
                String target = AvelIrisGraphImporter.shadowColor(buffer);
                if (attachments.contains(target)) continue;
                attachments.add(target);
                event.attach(target, shadowColorSlot(buffer, false), sceneBlend(program, buffer), true);
            }
        }
        if (event == null) return;
        event.attach("shadowtex0", slot("shadowtex0"), HOST_BLEND, true).end();
    }

    private void finishShadow() {
        AvelReferenceFacts.Shadow shadow = this.facts.shadowSpec();
        AvelTrace.Builder event = this.trace.event("EXTERNAL", AvelIrisGraphImporter.SHADOW_FINISH);
        boolean isUsed = false;
        for (int index = 0; index < SHADOW_COLOR_BUFFERS; index++) {
            if (!shadow.colorMipmaps()[index]) continue;
            String target = AvelIrisGraphImporter.shadowColor(index);
            event.read(target, shadowColorSlot(index, false)).write(target, shadowColorSlot(index, false), "");
            isUsed = true;
        }
        for (int index = 0; index < 2; index++) {
            if (!shadow.depthMipmaps()[index]) continue;
            String target = AvelIrisGraphImporter.shadowDepth(index);
            event.read(target, slot(target)).write(target, slot(target), "");
            isUsed = true;
        }
        if (isUsed) event.end();
    }

    private void opaqueScene() {
        AvelParticleOrdering particles = AvelParticleOrdering.resolve(this.pack.properties().flags(), hasDeferredDrawPrograms());
        sceneDraws(AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL, AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT);
        if (this.isJittered) this.trace.event("COPY", "copy:avel_opaqueTerrainDepth").read("depthtex0", slot("depthtex0")).write("avel_opaqueTerrainDepth", slot("avel_opaqueTerrainDepth"), "").end();
        sceneDraws(AvelGraphGeometry.ENTITIES, AvelGraphGeometry.BLOCK_ENTITIES, AvelGraphGeometry.DESTROY_OVERLAY, AvelGraphGeometry.LINES);
        if (particles != AvelParticleOrdering.AFTER) sceneDraws(AvelGraphGeometry.OPAQUE_PARTICLES);
        if (particles == AvelParticleOrdering.BEFORE) sceneDraws(AvelGraphGeometry.EARLY_PARTICLES);
        depthCopy("depthtex2");
        sceneDraws(AvelGraphGeometry.HAND_SOLID);
        depthCopy("depthtex1");
        this.drawsParticlesAfterDeferred = particles != AvelParticleOrdering.BEFORE;
    }

    private boolean drawsParticlesAfterDeferred;

    private void translucentScene() {
        sceneDraws(AvelGraphGeometry.TRANSLUCENT_ENTITIES, AvelGraphGeometry.TERRAIN_TRANSLUCENT, AvelGraphGeometry.TRIPWIRE, AvelGraphGeometry.LIGHTNING);
        if (this.drawsParticlesAfterDeferred) sceneDraws(AvelGraphGeometry.PARTICLES);
        sceneDraws(AvelGraphGeometry.CLOUDS, AvelGraphGeometry.WEATHER, AvelGraphGeometry.WORLD_BORDER, AvelGraphGeometry.HAND_TRANSLUCENT);
    }

    private boolean hasDeferredDrawPrograms() {
        for (int index = 0; index <= AvelProgramId.MAX_INDEX; index++) {
            AvelProgramSource source = this.pack.program(this.dimension, new AvelProgramId(AvelProgramKind.DEFERRED, index));
            if (source != null && !source.isCompute()) return true;
        }
        return false;
    }

    /** {@code AvelTargets.copyDepthInto}: a copy exists only when some program samples it. */
    private void depthCopy(String target) {
        if (!this.sampledDepths.contains(target)) return;
        this.trace.event("COPY", "copy:" + target).read("depthtex0", slot("depthtex0")).write(target, slot(target), "").end();
    }

    private void sceneDraws(AvelGraphGeometry... geometries) {
        for (AvelGraphGeometry geometry : geometries) sceneDraw(geometry);
    }

    private void sceneDraw(AvelGraphGeometry geometry) {
        String name = "gbuffers:" + geometry.name().toLowerCase(Locale.ROOT);
        AvelTrace.Builder event = this.trace.event("SCENE", name);
        AvelProgramSource primary = drawProgram(SCENE_KINDS.get(geometry).get(0));
        if (primary == null) {
            event.attach(AvelIrisGraphImporter.colorTarget(0), colorSlot(0), HOST_BLEND, true).detail("host");
        } else {
            List<String> attachments = new ArrayList<>();
            for (AvelProgramKind kind : SCENE_KINDS.get(geometry)) {
                AvelProgramSource program = drawProgram(kind);
                if (program == null) continue;
                readAll(event, this.facts.reads(program, 0));
                for (int buffer : this.facts.drawBuffers(program)) {
                    String target = AvelIrisGraphImporter.colorTarget(buffer);
                    if (attachments.contains(target)) continue;
                    attachments.add(target);
                    event.attach(target, colorSlot(buffer), sceneBlend(primary, buffer), true);
                }
            }
        }
        event.attach("depthtex0", slot("depthtex0"), HOST_BLEND, true).end();
    }

    static List<AvelProgramKind> kindsOf(AvelGraphGeometry geometry) {
        return SCENE_KINDS.get(geometry);
    }

    /** What today's runtime draws for a kind: the program and its blend on every draw buffer, or null when the host shader stays. */
    String drawSignature(AvelProgramKind kind) {
        AvelProgramSource program = drawProgram(kind);
        if (program == null) return null;
        StringBuilder signature = new StringBuilder(program.name());
        for (int buffer : this.facts.drawBuffers(program)) signature.append('|').append(buffer).append('=').append(sceneBlend(program, kind, buffer));
        return signature.toString();
    }

    private String sceneBlend(AvelProgramSource program, int buffer) {
        return sceneBlend(program, program.id().kind(), buffer);
    }

    /** The blend of a draw follows the kind the host asked for, not the kind of the program the pack answered with. */
    private String sceneBlend(AvelProgramSource program, AvelProgramKind kind, int buffer) {
        int[] drawBuffers = this.facts.drawBuffers(program);
        AvelPassDirectives.Blend[] attachmentBlends = this.passes.attachmentBlends(program.name(), drawBuffers);
        for (int attachment = 0; attachment < drawBuffers.length; attachment++) {
            if (drawBuffers[attachment] == buffer) return blend(attachmentBlends == null ? null : attachmentBlends[attachment], this.passes.programBlend(program.name(), kind), HOST_BLEND);
        }
        return blend(null, this.passes.programBlend(program.name(), kind), HOST_BLEND);
    }

    static String blend(AvelPassDirectives.Blend attachment, AvelPassDirectives.Blend program, String unset) {
        AvelPassDirectives.Blend blend = attachment != null ? attachment : program;
        if (blend == null) return unset;
        if (!blend.isEnabled()) return OFF_BLEND;
        return blend.srcRgb() + "," + blend.dstRgb() + "," + blend.srcAlpha() + "," + blend.dstAlpha();
    }

    /** Pack program of a kind, or null: the old runtime kept the host shader when there was none. */
    private AvelProgramSource drawProgram(AvelProgramKind kind) {
        AvelProgramSource source = this.pack.resolve(this.dimension, kind);
        return source == null || source.isCompute() ? null : source;
    }

    private void collectSampledDepths() {
        Set<AvelProgramSource> all = new LinkedHashSet<>();
        for (AvelProgramKind kind : AvelProgramKind.values()) {
            int lastIndex = kind.group().isNumbered() ? AvelProgramId.MAX_INDEX : 0;
            for (int index = 0; index <= lastIndex; index++) {
                AvelProgramId id = new AvelProgramId(kind, index);
                AvelProgramSource source = this.pack.program(this.dimension, id);
                if (source != null) all.add(source);
                AvelComputeChain chain = this.pack.computeChain(this.dimension, id);
                if (chain != null) all.addAll(chain.stages());
            }
            AvelProgramSource resolved = this.pack.resolve(this.dimension, kind);
            if (resolved != null) all.add(resolved);
        }
        for (AvelProgramSource source : all) {
            for (AvelGraphAccess access : this.facts.reads(source, 0)) {
                if (access.resource().startsWith("depthtex") || access.resource().equals("shadowtex1")) this.sampledDepths.add(access.resource());
            }
        }
    }

    private void readAll(AvelTrace.Builder event, List<AvelGraphAccess> accesses) {
        for (AvelGraphAccess access : accesses) readWrite(event, access);
    }

    private void readWrite(AvelTrace.Builder event, AvelGraphAccess access) {
        String slot = slotOfRead(access.resource());
        if (access.usage().reads()) event.read(access.resource(), slot);
        if (access.usage().writes()) event.write(access.resource(), slot, "");
    }

    private String slotOfRead(String resource) {
        if (resource.startsWith("colortex")) return colorSlot(Integer.parseInt(resource.substring("colortex".length())));
        if (resource.startsWith("shadowcolor")) return shadowColorSlot(Integer.parseInt(resource.substring("shadowcolor".length())), false);
        return slot(resource);
    }

    private static String slot(String resource) {
        return resource + ":A";
    }

    private String colorSlot(int index) {
        return colorSlot(index, false);
    }

    private String colorSlot(int index, boolean isWrite) {
        return "colortex" + index + (this.alternateColor[index] != isWrite ? ":B" : ":A");
    }

    private String shadowColorSlot(int index, boolean isWrite) {
        return "shadowcolor" + index + (this.alternateShadowColor[index] != isWrite ? ":B" : ":A");
    }

    private static Map<AvelGraphGeometry, List<AvelProgramKind>> sceneKinds() {
        Map<AvelGraphGeometry, List<AvelProgramKind>> kinds = new EnumMap<>(AvelGraphGeometry.class);
        kinds.put(AvelGraphGeometry.SKY, List.of(AvelProgramKind.GBUFFERS_SKYBASIC));
        kinds.put(AvelGraphGeometry.CELESTIAL, List.of(AvelProgramKind.GBUFFERS_SKYTEXTURED));
        kinds.put(AvelGraphGeometry.TERRAIN_SOLID, List.of(AvelProgramKind.GBUFFERS_TERRAIN_SOLID));
        kinds.put(AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, List.of(AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP));
        kinds.put(AvelGraphGeometry.TERRAIN_CUTOUT, List.of(AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT));
        kinds.put(AvelGraphGeometry.ENTITIES, List.of(AvelProgramKind.GBUFFERS_ENTITIES, AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT, AvelProgramKind.GBUFFERS_BLOCK, AvelProgramKind.GBUFFERS_TEXTURED));
        kinds.put(AvelGraphGeometry.BLOCK_ENTITIES, List.of(AvelProgramKind.GBUFFERS_BLOCK, AvelProgramKind.GBUFFERS_BLOCK_TRANSLUCENT, AvelProgramKind.GBUFFERS_TEXTURED));
        kinds.put(AvelGraphGeometry.LINES, List.of(AvelProgramKind.GBUFFERS_LINE));
        kinds.put(AvelGraphGeometry.DESTROY_OVERLAY, List.of(AvelProgramKind.GBUFFERS_DAMAGEDBLOCK));
        kinds.put(AvelGraphGeometry.OPAQUE_PARTICLES, List.of(AvelProgramKind.GBUFFERS_PARTICLES));
        kinds.put(AvelGraphGeometry.EARLY_PARTICLES, List.of(AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT));
        kinds.put(AvelGraphGeometry.PARTICLES, List.of(AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT));
        kinds.put(AvelGraphGeometry.HAND_SOLID, List.of(AvelProgramKind.GBUFFERS_HAND, AvelProgramKind.GBUFFERS_HAND_WATER, AvelProgramKind.GBUFFERS_TEXTURED));
        kinds.put(AvelGraphGeometry.TRANSLUCENT_ENTITIES, List.of(AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT, AvelProgramKind.GBUFFERS_ENTITIES));
        kinds.put(AvelGraphGeometry.TERRAIN_TRANSLUCENT, List.of(AvelProgramKind.GBUFFERS_WATER));
        kinds.put(AvelGraphGeometry.TRIPWIRE, List.of(AvelProgramKind.GBUFFERS_WATER));
        kinds.put(AvelGraphGeometry.LIGHTNING, List.of(AvelProgramKind.GBUFFERS_LIGHTNING));
        kinds.put(AvelGraphGeometry.CLOUDS, List.of(AvelProgramKind.GBUFFERS_CLOUDS));
        kinds.put(AvelGraphGeometry.WEATHER, List.of(AvelProgramKind.GBUFFERS_WEATHER));
        kinds.put(AvelGraphGeometry.WORLD_BORDER, List.of(AvelProgramKind.GBUFFERS_TEXTURED));
        kinds.put(AvelGraphGeometry.HAND_TRANSLUCENT, List.of(AvelProgramKind.GBUFFERS_HAND_WATER));
        return kinds;
    }
}
