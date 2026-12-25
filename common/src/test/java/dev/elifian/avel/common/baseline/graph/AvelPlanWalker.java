package dev.elifian.avel.common.baseline.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;

import dev.elifian.avel.common.graph.AvelPlanAccess;
import dev.elifian.avel.common.graph.AvelPlanAttachment;
import dev.elifian.avel.common.graph.AvelPlanBarrier;
import dev.elifian.avel.common.graph.AvelPlanResource;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Executes a compiled {@link AvelFramePlan} on paper the way the plan's executor would: conditions from the host
 * flags, clears before the first use, the physical side of every pair, flips after the step. Every executed step goes
 * to the trace, and every read of something a storage write dirtied is checked for a barrier.
 */
final class AvelPlanWalker {
    private static final String HOST_BLEND = "HOST";
    private static final String COMPUTE_SUFFIX = ":compute";

    private final AvelFramePlan plan;
    private final AvelTrace trace;
    private final AvelFrameSizes sizes;
    private final Map<String, int[]> localSizes;
    private final AvelPlanState state;
    private Map<String, AvelTrace.Event> reference = Map.of();
    private final List<String> barrierProblems = new ArrayList<>();

    AvelPlanWalker(AvelFramePlan plan, AvelTrace trace, AvelFrameSizes sizes, Map<String, int[]> localSizes) {
        this.plan = plan;
        this.trace = trace;
        this.sizes = sizes;
        this.localSizes = localSizes;
        this.state = plan.newState();
    }

    List<String> barrierProblems() {
        return this.barrierProblems;
    }

    void frame(boolean isSetup, boolean drawsShadow, boolean redrawsShadow, boolean isJittered, Map<String, AvelTrace.Event> reference) {
        this.reference = reference;
        setFlag(AvelHostGraphIds.SETUP_FRAME, isSetup);
        setFlag(AvelHostGraphIds.SHADOW_FRAME, drawsShadow);
        setFlag(AvelHostGraphIds.SHADOW_REDRAW, redrawsShadow);
        setFlag(AvelHostGraphIds.JITTERED, isJittered);
        this.trace.beginFrame();
        Map<Integer, String> dirty = new HashMap<>();
        List<AvelPlanStep> steps = this.plan.steps();
        for (int i = 0; i < steps.size(); i++) {
            AvelPlanStep step = steps.get(i);
            if (step instanceof AvelPlanStep.Clear clear) {
                if (clear.condition().test(this.state)) clear(clear);
            } else if (step instanceof AvelPlanStep.Run run && run.condition().test(this.state)) {
                run(i, run, dirty);
            }
        }
        this.state.endFrame();
    }

    private void setFlag(String name, boolean value) {
        int index = this.plan.flagIndex(name);
        if (index >= 0) this.state.setFlag(index, value);
    }

    private void clear(AvelPlanStep.Clear step) {
        for (int resource : step.resources()) {
            AvelPlanResource planResource = this.plan.resources().get(resource);
            this.trace.clear(planResource.id(), slot(resource, AvelPlanAccess.Side.CURRENT, 0), clearValue(planResource));
        }
    }

    private void run(int stepIndex, AvelPlanStep.Run run, Map<Integer, String> dirty) {
        for (AvelPlanAttachment attachment : run.attachments()) {
            if (attachment.load() != AvelPlanAttachment.Load.CLEAR) continue;
            AvelPlanResource resource = this.plan.resources().get(attachment.access().resource());
            this.trace.clear(resource.id(), slot(attachment.access()), clearValue(resource));
        }
        checkBarriers(stepIndex, run, dirty);
        AvelGraphWork work = run.node().work();
        if (work instanceof AvelGraphWork.Flip) {
            this.state.flip(run.flipsAfter());
            return;
        }
        AvelTrace.Builder event = this.trace.event(type(work), work instanceof AvelGraphWork.Compute ? run.node().id().replace(COMPUTE_SUFFIX, "") : run.node().id());
        boolean isScene = work instanceof AvelGraphWork.SceneDraw;
        if (isScene) {
            AvelTrace.Event today = this.reference.get(this.trace.nextKey("SCENE", run.node().id()));
            if (today != null) event.onlyProducing(AvelParity.resources(today.writes()));
        }
        boolean isPartial = work instanceof AvelGraphWork.Fullscreen fullscreen && !fullscreen.viewport().isFull();
        List<String> sizesText = new ArrayList<>();
        for (AvelPlanAccess access : run.accesses()) {
            if (isAttachment(run, access)) continue;
            String id = this.plan.resources().get(access.resource()).id();
            if (access.usage().reads()) event.read(id, slot(access));
            if (access.usage().writes()) event.write(id, slot(access), "");
        }
        for (AvelPlanAttachment attachment : run.attachments()) {
            AvelPlanAccess access = attachment.access();
            AvelPlanResource resource = this.plan.resources().get(access.resource());
            boolean isDepth = resource.definition() instanceof AvelGraphResource.Texture texture && texture.isDepth();
            String tag = isDepth ? HOST_BLEND : blend(attachment.blend());
            boolean readsOld = isScene || isDepth || isPartial || !tag.equals("OFF");
            event.attach(resource.id(), slot(access), tag, readsOld);
            if (!isDepth) sizesText.add(pixels(resource));
        }
        event.detail(detail(work, run, sizesText)).end();
        this.state.flip(run.flipsAfter());
    }

    private String detail(AvelGraphWork work, AvelPlanStep.Run run, List<String> attachmentSizes) {
        if (work instanceof AvelGraphWork.Fullscreen fullscreen) {
            if (run.attachments().size() == 1 && this.plan.resources().get(run.attachments().get(0).access().resource()).id().equals(AvelHostGraphIds.OUTPUT)) return "screen";
            AvelGraphViewport viewport = fullscreen.viewport();
            StringBuilder text = new StringBuilder();
            for (String size : attachmentSizes) text.append(size).append(' ');
            return text.append(viewport.isFull() ? "full" : "viewport(" + viewport.scale() + "," + viewport.x() + "," + viewport.y() + ")").toString();
        }
        if (work instanceof AvelGraphWork.Compute compute) return dispatch(compute);
        if (work instanceof AvelGraphWork.SceneDraw scene) return scene.defaultShader().equals(AvelIrisGraphImporter.HOST_SHADER) ? "host" : "";
        return "";
    }

    private String dispatch(AvelGraphWork.Compute compute) {
        int[] localSize = this.localSizes.get(compute.shader().program());
        AvelGraphDispatch dispatch = compute.dispatch();
        if (dispatch instanceof AvelGraphDispatch.Groups groups) return "groups" + AvelWorkGroups.format(groups.x(), groups.y(), groups.z());
        if (dispatch instanceof AvelGraphDispatch.Scaled scaled) return "groups" + AvelWorkGroups.ofScale(localSize, scaled.x(), scaled.y(), this.sizes.renderWidth(), this.sizes.renderHeight());
        if (dispatch instanceof AvelGraphDispatch.ShadowScaled scaled) return "groups" + AvelWorkGroups.ofScale(localSize, scaled.x(), scaled.y(), this.sizes.shadow(), this.sizes.shadow());
        AvelGraphDispatch.Indirect indirect = (AvelGraphDispatch.Indirect) dispatch;
        return "indirect(" + indirect.buffer() + "," + indirect.offset() + ")";
    }

    private static String type(AvelGraphWork work) {
        if (work instanceof AvelGraphWork.SceneDraw) return "SCENE";
        if (work instanceof AvelGraphWork.Fullscreen) return "PASS";
        if (work instanceof AvelGraphWork.Compute) return "COMPUTE";
        if (work instanceof AvelGraphWork.Copy) return "COPY";
        if (work instanceof AvelGraphWork.Mipmaps) return "MIP";
        return "EXTERNAL";
    }

    private static boolean isAttachment(AvelPlanStep.Run run, AvelPlanAccess access) {
        for (AvelPlanAttachment attachment : run.attachments()) {
            if (attachment.access().equals(access)) return true;
        }
        return false;
    }

    /** Pixel size of a texture resource at the walker's frame sizes, or null when the plan dropped it. */
    String pixelsOf(String id) {
        int index = this.plan.resourceIndex(id);
        return index < 0 ? null : pixels(this.plan.resources().get(index));
    }

    private String pixels(AvelPlanResource resource) {
        AvelGraphSize size = ((AvelGraphResource.Texture) resource.definition()).size();
        int[] pixels;
        if (size instanceof AvelGraphSize.Scaled scaled) pixels = new int[] {scaled.width(this.sizes.renderWidth()), scaled.height(this.sizes.renderHeight())};
        else if (size instanceof AvelGraphSize.Fixed fixed) pixels = new int[] {fixed.width(), fixed.height()};
        else if (size instanceof AvelGraphSize.ShadowMap) pixels = new int[] {this.sizes.shadow(), this.sizes.shadow()};
        else if (size instanceof AvelGraphSize.Screen) pixels = new int[] {this.sizes.screenWidth(), this.sizes.screenHeight()};
        else pixels = new int[] {this.sizes.renderWidth(), this.sizes.renderHeight()};
        return pixels[0] + "x" + pixels[1];
    }

    private void checkBarriers(int stepIndex, AvelPlanStep.Run run, Map<Integer, String> dirty) {
        for (AvelPlanAccess access : run.accesses()) {
            if (access.usage().reads() && dirty.containsKey(access.resource()) && !hasBarrier(stepIndex, run, access.resource())) {
                this.barrierProblems.add(run.node().id() + " reads " + this.plan.resources().get(access.resource()).id() + " written by " + dirty.get(access.resource()) + " with no barrier");
            }
            if (access.usage().reads() && dirty.containsKey(access.resource())) dirty.remove(access.resource());
        }
        for (AvelPlanAccess access : run.accesses()) {
            if (access.usage().writes() && access.usage().layout() == AvelGraphUsage.Layout.GENERAL) dirty.put(access.resource(), run.node().id());
        }
    }

    private boolean hasBarrier(int stepIndex, AvelPlanStep.Run run, int resource) {
        for (AvelPlanBarrier barrier : run.barriers()) {
            if (barrier.access().resource() == resource) return true;
        }
        for (AvelGraphAnchor anchor : AvelGraphAnchor.values()) {
            if (!this.plan.segment(anchor).contains(stepIndex)) continue;
            for (AvelPlanBarrier barrier : this.plan.segment(anchor).barriers()) {
                if (barrier.access().resource() == resource) return true;
            }
        }
        return false;
    }

    private String slot(AvelPlanAccess access) {
        return slot(access.resource(), access.side(), access.age());
    }

    private String slot(int resource, AvelPlanAccess.Side side, int age) {
        AvelPlanResource planResource = this.plan.resources().get(resource);
        int position = planResource.textures().indexOf(this.state.texture(resource, side, age));
        return planResource.id() + (position <= 0 ? ":A" : ":B");
    }

    private static String clearValue(AvelPlanResource resource) {
        return resource.definition() instanceof AvelGraphResource.Texture texture ? clearValue(texture.clear()) : "none";
    }

    static String blend(AvelGraphBlend blend) {
        if (blend == null || blend.isHost()) return HOST_BLEND;
        if (!blend.isEnabled()) return "OFF";
        return blend.sourceColor() + "," + blend.destinationColor() + "," + blend.sourceAlpha() + "," + blend.destinationAlpha();
    }

    static String clearValue(AvelGraphClear clear) {
        AvelGraphClear value = clear.value();
        if (value instanceof AvelGraphClear.Fog) return "fog";
        if (value instanceof AvelGraphClear.Color color) return colorValue(new float[] {color.red(), color.green(), color.blue(), color.alpha()});
        if (value instanceof AvelGraphClear.Depth depth) return "depth(" + depth.depth() + ")";
        return "none";
    }

    static String colorValue(float[] color) {
        return "c(" + color[0] + "," + color[1] + "," + color[2] + "," + color[3] + ")";
    }
}
