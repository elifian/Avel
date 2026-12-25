package dev.elifian.avel.common.runtime.draw;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.ProjectionType;
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import dev.elifian.avel.common.Avel;
//$$ import dev.elifian.avel.common.AvelWorldPhase;
//$$ import dev.elifian.avel.common.api.pass.AvelPhase;
//$$ import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
//$$ import dev.elifian.avel.common.api.pass.AvelTranslucentLayer;
//$$ import dev.elifian.avel.common.api.shader.AvelProgramFamily;
//$$ import dev.elifian.avel.common.runtime.draw.AvelFeatureFrame;
//$$ import dev.elifian.avel.common.runtime.draw.AvelParticles;
//$$ import dev.elifian.avel.common.runtime.host.AvelFrameInput;
//$$ import dev.elifian.avel.common.runtime.host.AvelRuntime;
//$$ import dev.elifian.avel.common.runtime.host.AvelWorld;
//$$ import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import java.util.ArrayList;
//$$ import java.util.Comparator;
//$$ import java.util.EnumMap;
//$$ import java.util.IdentityHashMap;
//$$ import java.util.List;
//$$ import java.util.Map;
//$$ import java.util.Objects;
//$$ import java.util.function.Consumer;
//$$ import net.minecraft.client.Camera;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import org.joml.Matrix4f;
//$$ import org.joml.Matrix4fc;
//$$
//$$ public final class AvelPhaseRenderers {
    //$$ private static final int BUFFER_BYTES = 1 << 18;
//$$
    //$$ private final Consumer<String> problemReporter;
    //$$ private final List<AvelPhaseRenderer.Registration> registrations = new ArrayList<>();
    //$$ private final Map<AvelPhase, List<AvelPhaseRenderer.Registration>> byPhase = new EnumMap<>(AvelPhase.class);
    //$$ private final Map<AvelTranslucentLayer, List<AvelPhaseRenderer.Registration>> byLayer = new EnumMap<>(AvelTranslucentLayer.class);
    //$$ private final Map<AvelPhaseRenderer.Registration, AvelFeatureFrame> frames = new IdentityHashMap<>();
    //$$ private final List<AvelFeatureFrame> releasedFrames = new ArrayList<>();
    //$$ private final AvelFeatureFrame shadowFrame = new AvelFeatureFrame("Avel phase renderer shadows", BUFFER_BYTES);
    //$$ private final DrawContext context = new DrawContext();
    //$$ private List<AvelPhaseRenderer.Registration> active = List.of();
    //$$ private List<AvelPhaseRenderer.Registration> shadowCasters = List.of();
    //$$ private RenderPass mainPass;
    //$$ private boolean hasDrawnLastLayer;
//$$
    //$$ public AvelPhaseRenderers(Consumer<String> problemReporter) {
        //$$ this.problemReporter = problemReporter;
    //$$ }
//$$
    //$$ public void register(AvelPhaseRenderer.Registration registration) {
        //$$ Objects.requireNonNull(registration, "registration");
        //$$ if (!this.registrations.contains(registration)) {
            //$$ this.registrations.add(registration);
            //$$ rebuildLookups();
        //$$ }
    //$$ }
//$$
    //$$ public void unregister(AvelPhaseRenderer.Registration registration) {
        //$$ if (this.registrations.remove(registration)) {
            //$$ AvelFeatureFrame frame = this.frames.remove(registration);
            //$$ if (frame != null) {
                //$$ frame.close();
                //$$ this.releasedFrames.add(frame);
            //$$ }
            //$$ rebuildLookups();
        //$$ }
    //$$ }
//$$
    //$$ boolean isEmpty() {
        //$$ return this.registrations.isEmpty();
    //$$ }
//$$
    //$$ public void beginFrame() {
        //$$ this.hasDrawnLastLayer = false;
    //$$ }
//$$
    //$$ public void prepareMainPass() {
        //$$ AvelFrameInput frameInput = AvelWorldFrame.frameInput();
        //$$ if (this.active.isEmpty() || frameInput.camera == null) return;
        //$$ AvelRuntime runtime = AvelWorld.runtime();
        //$$ for (AvelPhaseRenderer.Registration registration : this.active) {
            //$$ AvelFeatureFrame frame = this.frames.computeIfAbsent(registration, AvelPhaseRenderers::createFrame);
            //$$ ChaosGpuTexture translucentDepth = registration.readsTranslucentDepth() ? runtime.translucentDepthTexture() : null;
            //$$ this.context.prepareMain(registration, frameInput, frame, translucentDepth);
            //$$ try {
                //$$ registration.renderer().draw(this.context);
                //$$ frame.prepareInWorldSpace(ProjectionType.PERSPECTIVE);
            //$$ } catch (RuntimeException exception) {
                //$$ frame.prepareInWorldSpace(ProjectionType.PERSPECTIVE);
                //$$ reportFailure(registration, exception);
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ public void beginMainPass(RenderPass renderPass) {
        //$$ this.mainPass = renderPass;
    //$$ }
//$$
    //$$ public void endMainPass() {
        //$$ this.mainPass = null;
        //$$ for (AvelFeatureFrame frame : this.frames.values()) frame.close();
    //$$ }
//$$
    //$$ public void endFrame() {
        //$$ for (AvelFeatureFrame frame : this.frames.values()) frame.endFrame();
        //$$ this.shadowFrame.endFrame();
        //$$ for (AvelFeatureFrame frame : this.releasedFrames) frame.release();
        //$$ this.releasedFrames.clear();
    //$$ }
//$$
    //$$ public void phaseEnding(AvelPhase ending, AvelPhase next) {
        //$$ if (ending == null || this.registrations.isEmpty()) return;
        //$$ drawAll(this.byPhase.get(ending));
        //$$ if (ending == AvelPhase.TERRAIN_TRANSLUCENT) {
            //$$ drawAll(this.byPhase.get(AvelPhase.TRIPWIRE));
            //$$ drawAll(this.byLayer.get(AvelTranslucentLayer.AFTER_WATER));
        //$$ }
        //$$ if (isLeavingWorldTranslucents(ending, next) && !this.hasDrawnLastLayer) {
            //$$ this.hasDrawnLastLayer = true;
            //$$ drawAll(this.byLayer.get(AvelTranslucentLayer.LAST));
        //$$ }
    //$$ }
//$$
    //$$ public void phaseEntered(AvelPhase entered) {
        //$$ if (entered == AvelPhase.TERRAIN_TRANSLUCENT && !this.registrations.isEmpty()) {
            //$$ drawAll(this.byLayer.get(AvelTranslucentLayer.BEFORE_WATER));
        //$$ }
    //$$ }
//$$
    //$$ public void collectShadowBounds(AvelPhaseRenderer.ShadowBoxes boxes) {
        //$$ for (AvelPhaseRenderer.Registration registration : this.shadowCasters) {
            //$$ if (registration.shadowBounds() != null) registration.shadowBounds().collect(boxes);
            //$$ else boxes.markUnbounded();
        //$$ }
    //$$ }
//$$
    //$$ public void drawShadowCasters(boolean isTranslucentPass, Camera camera, Matrix4fc shadowModelView, Matrix4fc projection, Consumer<AvelWorldPhase> enterShadowPhase) {
        //$$ if (this.shadowCasters.isEmpty()) return;
        //$$ AvelRuntime runtime = AvelWorld.runtime();
        //$$ for (AvelPhaseRenderer.Registration registration : sortedThisFrame(this.shadowCasters)) {
            //$$ boolean isTranslucent = registration.translucentLayer() != null;
            //$$ if (isTranslucent != isTranslucentPass) {
                //$$ continue;
            //$$ }
            //$$ enterShadowPhase.accept(shadowPhaseOf(registration));
            //$$ this.context.prepareShadow(registration, camera, shadowModelView, projection, this.shadowFrame);
            //$$ runtime.forceDrawFamily(registration.family());
            //$$ AvelParticles.lockPhase(true);
            //$$ try {
                //$$ registration.renderer().draw(this.context);
                //$$ this.shadowFrame.drawToMainTarget(() -> "Avel phase renderer shadow", ProjectionType.ORTHOGRAPHIC);
            //$$ } catch (RuntimeException exception) {
                //$$ this.shadowFrame.prepareInWorldSpace(ProjectionType.ORTHOGRAPHIC);
                //$$ this.shadowFrame.close();
                //$$ reportFailure(registration, exception);
            //$$ } finally {
                //$$ AvelParticles.lockPhase(false);
                //$$ runtime.forceDrawFamily(null);
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private static AvelFeatureFrame createFrame(AvelPhaseRenderer.Registration registration) {
        //$$ return new AvelFeatureFrame("Avel phase renderer " + registration.owner(), BUFFER_BYTES);
    //$$ }
//$$
    //$$ private static boolean isLeavingWorldTranslucents(AvelPhase ending, AvelPhase next) {
        //$$ boolean isWorldTranslucentPhase = ending.ordinal() >= AvelPhase.TERRAIN_TRANSLUCENT.ordinal() && ending != AvelPhase.HAND_TRANSLUCENT;
        //$$ boolean isLeavingThem = next == null || next == AvelPhase.HAND_TRANSLUCENT || next == AvelPhase.COMPOSITE || next == AvelPhase.FINAL;
        //$$ return isWorldTranslucentPhase && isLeavingThem;
    //$$ }
//$$
    //$$ private void drawAll(List<AvelPhaseRenderer.Registration> renderers) {
        //$$ if (renderers == null || renderers.isEmpty() || this.mainPass == null) return;
        //$$ AvelRuntime runtime = AvelWorld.runtime();
        //$$ for (AvelPhaseRenderer.Registration registration : sortedThisFrame(renderers)) {
            //$$ AvelFeatureFrame frame = this.frames.get(registration);
            //$$ if (frame == null) {
                //$$ continue;
            //$$ }
            //$$ if (registration.readsTranslucentDepth()) runtime.copyTranslucentDepth();
            //$$ runtime.forceDrawFamily(registration.family());
            //$$ AvelParticles.lockPhase(true);
            //$$ try {
                //$$ frame.execute(this.mainPass);
            //$$ } finally {
                //$$ AvelParticles.lockPhase(false);
                //$$ runtime.forceDrawFamily(null);
            //$$ }
        //$$ }
    //$$ }
//$$
    //$$ private void reportFailure(AvelPhaseRenderer.Registration registration, RuntimeException exception) {
        //$$ Avel.LOGGER.error("Phase renderer of {} failed and was removed", registration.owner(), exception);
        //$$ this.problemReporter.accept("Phase renderer of " + registration.owner() + " failed: " + exception);
        //$$ unregister(registration);
    //$$ }
//$$
    //$$ private void rebuildLookups() {
        //$$ this.byPhase.clear();
        //$$ this.byLayer.clear();
        //$$ List<AvelPhaseRenderer.Registration> casters = new ArrayList<>();
        //$$ for (AvelPhaseRenderer.Registration registration : this.registrations) {
            //$$ if (registration.phase() != null) {
                //$$ this.byPhase.computeIfAbsent(registration.phase(), phase -> new ArrayList<>()).add(registration);
            //$$ } else {
                //$$ this.byLayer.computeIfAbsent(registration.translucentLayer(), layer -> new ArrayList<>()).add(registration);
            //$$ }
            //$$ if (registration.castsShadow()) casters.add(registration);
        //$$ }
        //$$ this.byPhase.replaceAll((phase, renderers) -> List.copyOf(renderers));
        //$$ this.byLayer.replaceAll((layer, renderers) -> List.copyOf(renderers));
        //$$ this.active = List.copyOf(this.registrations);
        //$$ this.shadowCasters = List.copyOf(casters);
    //$$ }
//$$
    //$$ private static List<AvelPhaseRenderer.Registration> sortedThisFrame(List<AvelPhaseRenderer.Registration> renderers) {
        //$$ if (renderers.size() < 2) return renderers;
        //$$ List<SortedRegistration> keyed = new ArrayList<>(renderers.size());
        //$$ for (AvelPhaseRenderer.Registration registration : renderers) {
            //$$ keyed.add(new SortedRegistration(registration, registration.sortKey().getAsDouble()));
        //$$ }
        //$$ keyed.sort(Comparator.comparingDouble(SortedRegistration::sortKey).reversed());
        //$$ List<AvelPhaseRenderer.Registration> sorted = new ArrayList<>(keyed.size());
        //$$ for (SortedRegistration sortedRegistration : keyed) sorted.add(sortedRegistration.registration());
        //$$ return sorted;
    //$$ }
//$$
    //$$ private static AvelWorldPhase shadowPhaseOf(AvelPhaseRenderer.Registration registration) {
        //$$ if (registration.translucentLayer() != null) return AvelWorldPhase.TERRAIN_TRANSLUCENT;
        //$$ return switch (registration.phase()) {
            //$$ case TERRAIN_OPAQUE -> AvelWorldPhase.TERRAIN_OPAQUE;
            //$$ case BLOCK_ENTITIES -> AvelWorldPhase.BLOCK_ENTITIES;
            //$$ case TERRAIN_TRANSLUCENT, TRIPWIRE -> AvelWorldPhase.TERRAIN_TRANSLUCENT;
            //$$ default -> AvelWorldPhase.ENTITIES;
        //$$ };
    //$$ }
//$$
    //$$ private record SortedRegistration(AvelPhaseRenderer.Registration registration, double sortKey) {
    //$$ }
//$$
    //$$ private static final class DrawContext implements AvelPhaseRenderer.Context {
        //$$ private final PoseStack poseStack = new PoseStack();
        //$$ private final Matrix4f projection = new Matrix4f();
        //$$ private AvelPhaseRenderer.Registration registration;
        //$$ private AvelPhase phase;
        //$$ private Camera camera;
        //$$ private float partialTick;
        //$$ private boolean isShadowPass;
        //$$ private AvelFeatureFrame frame;
        //$$ private ChaosGpuTexture translucentDepthTexture;
//$$
        //$$ void prepareMain(AvelPhaseRenderer.Registration registration, AvelFrameInput frameInput, AvelFeatureFrame frame, ChaosGpuTexture translucentDepthTexture) {
            //$$ prepare(registration, frameInput.camera, frameInput.modelView, frameInput.projection, frame);
            //$$ this.partialTick = frameInput.partialTick;
            //$$ this.isShadowPass = false;
            //$$ this.translucentDepthTexture = translucentDepthTexture;
        //$$ }
//$$
        //$$ void prepareShadow(AvelPhaseRenderer.Registration registration, Camera camera, Matrix4fc shadowModelView, Matrix4fc projection, AvelFeatureFrame frame) {
            //$$ prepare(registration, camera, shadowModelView, projection, frame);
            //$$ this.partialTick = AvelWorldFrame.frameInput().partialTick;
            //$$ this.isShadowPass = true;
            //$$ this.translucentDepthTexture = null;
        //$$ }
//$$
        //$$ private void prepare(AvelPhaseRenderer.Registration registration, Camera camera, Matrix4fc modelView, Matrix4fc projection, AvelFeatureFrame frame) {
            //$$ this.registration = registration;
            //$$ this.phase = registration.phase() != null ? registration.phase() : AvelPhase.TERRAIN_TRANSLUCENT;
            //$$ this.camera = camera;
            //$$ this.frame = frame;
            //$$ this.projection.set(projection);
            //$$ this.poseStack.setIdentity();
            //$$ this.poseStack.last().pose().set(modelView);
            //$$ this.poseStack.last().normal().set(modelView);
        //$$ }
//$$
        //$$ @Override
        //$$ public AvelPhase phase() {
            //$$ return this.phase;
        //$$ }
//$$
        //$$ @Override
        //$$ public AvelTranslucentLayer translucentLayer() {
            //$$ return this.registration.translucentLayer();
        //$$ }
//$$
        //$$ @Override
        //$$ public AvelProgramFamily family() {
            //$$ return this.registration.family();
        //$$ }
//$$
        //$$ @Override
        //$$ public float partialTick() {
            //$$ return this.partialTick;
        //$$ }
//$$
        //$$ @Override
        //$$ public Camera camera() {
            //$$ return this.camera;
        //$$ }
//$$
        //$$ @Override
        //$$ public PoseStack poseStack() {
            //$$ return this.poseStack;
        //$$ }
//$$
        //$$ @Override
        //$$ public Matrix4fc projection() {
            //$$ return this.projection;
        //$$ }
//$$
        //$$ @Override
        //$$ public MultiBufferSource bufferSource() {
            //$$ return this.frame.submits();
        //$$ }
//$$
        //$$ @Override
        //$$ public boolean isShadowPass() {
            //$$ return this.isShadowPass;
        //$$ }
//$$
        //$$ @Override
        //$$ public ChaosGpuTexture translucentDepthTexture() {
            //$$ return this.translucentDepthTexture;
        //$$ }
    //$$ }
//$$ }
//#else
import com.mojang.blaze3d.systems.RenderSystem;
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.joml.Matrix4fStack;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.pass.AvelPhase;
import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.avel.common.api.pass.AvelTranslucentLayer;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class AvelPhaseRenderers {
    private static final int BUFFER_BYTES = 1 << 18;
    private static final int NO_TEXTURE = 0;

    private final Consumer<String> problemReporter;
    private final List<AvelPhaseRenderer.Registration> registrations = new ArrayList<>();
    private final Map<AvelPhase, List<AvelPhaseRenderer.Registration>> byPhase = new EnumMap<>(AvelPhase.class);
    private final Map<AvelTranslucentLayer, List<AvelPhaseRenderer.Registration>> byLayer = new EnumMap<>(AvelTranslucentLayer.class);
    private final DrawContext context = new DrawContext();
    private final Matrix4f shadowProjection = new Matrix4f();
    private List<AvelPhaseRenderer.Registration> shadowCasters = List.of();
    private MultiBufferSource.BufferSource bufferSource;
    private boolean hasDrawnLastLayer;

    public AvelPhaseRenderers(Consumer<String> problemReporter) {
        this.problemReporter = problemReporter;
    }

    public void register(AvelPhaseRenderer.Registration registration) {
        Objects.requireNonNull(registration, "registration");
        if (!this.registrations.contains(registration)) {
            this.registrations.add(registration);
            rebuildLookups();
        }
    }

    public void unregister(AvelPhaseRenderer.Registration registration) {
        if (this.registrations.remove(registration)) rebuildLookups();
    }

    boolean isEmpty() {
        return this.registrations.isEmpty();
    }

    public void beginFrame() {
        this.hasDrawnLastLayer = false;
    }

    public void phaseEnding(AvelPhase ending, AvelPhase next) {
        if (ending == null || this.registrations.isEmpty()) return;
        drawAll(this.byPhase.get(ending), ending, null);
        if (ending == AvelPhase.TERRAIN_TRANSLUCENT) {
            drawAll(this.byLayer.get(AvelTranslucentLayer.AFTER_WATER), ending, AvelTranslucentLayer.AFTER_WATER);
        }
        if (isLeavingWorldTranslucents(ending, next) && !this.hasDrawnLastLayer) {
            this.hasDrawnLastLayer = true;
            drawAll(this.byLayer.get(AvelTranslucentLayer.LAST), ending, AvelTranslucentLayer.LAST);
        }
    }

    public void phaseEntered(AvelPhase entered) {
        if (entered == AvelPhase.TERRAIN_TRANSLUCENT && !this.registrations.isEmpty()) {
            drawAll(this.byLayer.get(AvelTranslucentLayer.BEFORE_WATER), entered, AvelTranslucentLayer.BEFORE_WATER);
        }
    }

    public void collectShadowBounds(AvelPhaseRenderer.ShadowBoxes boxes) {
        for (AvelPhaseRenderer.Registration registration : this.shadowCasters) {
            if (registration.shadowBounds() != null) registration.shadowBounds().collect(boxes);
            else boxes.markUnbounded();
        }
    }

    public void drawShadowCasters(boolean isTranslucentPass, Camera camera, Matrix4fc shadowModelView, Matrix4fc projection, Consumer<AvelWorldPhase> enterShadowPhase) {
        if (this.shadowCasters.isEmpty()) return;
        for (AvelPhaseRenderer.Registration registration : sortedThisFrame(this.shadowCasters)) {
            boolean isTranslucent = registration.translucentLayer() != null;
            if (isTranslucent != isTranslucentPass) continue;
            enterShadowPhase.accept(shadowPhaseOf(registration));
            this.context.prepareShadow(registration, camera, shadowModelView, projection);
            drawWithShadowMatrices(registration, projection);
        }
    }

    private static boolean isLeavingWorldTranslucents(AvelPhase ending, AvelPhase next) {
        boolean isWorldTranslucentPhase = ending.ordinal() >= AvelPhase.TERRAIN_TRANSLUCENT.ordinal() && ending != AvelPhase.HAND_TRANSLUCENT;
        boolean isLeavingThem = next == null || next == AvelPhase.HAND_TRANSLUCENT || next == AvelPhase.COMPOSITE || next == AvelPhase.FINAL;
        return isWorldTranslucentPhase && isLeavingThem;
    }

    private void drawAll(List<AvelPhaseRenderer.Registration> renderers, AvelPhase phase, AvelTranslucentLayer layer) {
        if (renderers == null || renderers.isEmpty()) return;
        AvelFrameInput frameInput = AvelWorldFrame.frameInput();
        if (frameInput.camera == null) return;
        for (AvelPhaseRenderer.Registration registration : sortedThisFrame(renderers)) {
            int translucentDepth = registration.readsTranslucentDepth() ? AvelWorld.runtime().copyTranslucentDepth() : NO_TEXTURE;
            this.context.prepareMain(registration, phase, layer, frameInput, translucentDepth);
            drawWithIdentityModelView(registration);
        }
    }

    private void drawWithIdentityModelView(AvelPhaseRenderer.Registration registration) {
        pushIdentityModelView();
        try {
            drawForcingFamily(registration);
        } finally {
            popModelView();
        }
    }

    private void drawWithShadowMatrices(AvelPhaseRenderer.Registration registration, Matrix4fc projection) {
        Matrix4f savedProjection = RenderSystem.getProjectionMatrix();
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(this.shadowProjection.set(projection), VertexSorting.ORTHOGRAPHIC_Z);
        try {
            drawWithIdentityModelView(registration);
        } finally {
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
        }
    }

    private void drawForcingFamily(AvelPhaseRenderer.Registration registration) {
        AvelWorld.runtime().forceDrawFamily(registration.family());
        try {
            registration.renderer().draw(this.context);
            buffers().endBatch();
        } catch (RuntimeException exception) {
            reportFailure(registration, exception);
        } finally {
            AvelWorld.runtime().forceDrawFamily(null);
        }
    }

    private void reportFailure(AvelPhaseRenderer.Registration registration, RuntimeException exception) {
        Avel.LOGGER.error("Phase renderer of {} failed and was removed", registration.owner(), exception);
        this.problemReporter.accept("Phase renderer of " + registration.owner() + " failed: " + exception);
        unregister(registration);
    }

    private MultiBufferSource.BufferSource buffers() {
        if (this.bufferSource == null) {
//#if MC >= 1.21.1
            this.bufferSource = MultiBufferSource.immediate(new ByteBufferBuilder(BUFFER_BYTES));
//#else
            //$$ this.bufferSource = MultiBufferSource.immediate(new BufferBuilder(BUFFER_BYTES));
//#endif
        }
        return this.bufferSource;
    }

    private void rebuildLookups() {
        this.byPhase.clear();
        this.byLayer.clear();
        List<AvelPhaseRenderer.Registration> casters = new ArrayList<>();
        for (AvelPhaseRenderer.Registration registration : this.registrations) {
            if (registration.phase() != null) {
                this.byPhase.computeIfAbsent(registration.phase(), phase -> new ArrayList<>()).add(registration);
            } else {
                this.byLayer.computeIfAbsent(registration.translucentLayer(), layer -> new ArrayList<>()).add(registration);
            }
            if (registration.castsShadow()) casters.add(registration);
        }
        this.byPhase.replaceAll((phase, renderers) -> List.copyOf(renderers));
        this.byLayer.replaceAll((layer, renderers) -> List.copyOf(renderers));
        this.shadowCasters = List.copyOf(casters);
    }

    private static List<AvelPhaseRenderer.Registration> sortedThisFrame(List<AvelPhaseRenderer.Registration> renderers) {
        if (renderers.size() < 2) return renderers;
        List<SortedRegistration> keyed = new ArrayList<>(renderers.size());
        for (AvelPhaseRenderer.Registration registration : renderers) {
            keyed.add(new SortedRegistration(registration, registration.sortKey().getAsDouble()));
        }
        keyed.sort(Comparator.comparingDouble(SortedRegistration::sortKey).reversed());
        List<AvelPhaseRenderer.Registration> sorted = new ArrayList<>(keyed.size());
        for (SortedRegistration sortedRegistration : keyed) sorted.add(sortedRegistration.registration());
        return sorted;
    }

    private static AvelWorldPhase shadowPhaseOf(AvelPhaseRenderer.Registration registration) {
        if (registration.translucentLayer() != null) return AvelWorldPhase.TERRAIN_TRANSLUCENT;
        return switch (registration.phase()) {
            case TERRAIN_OPAQUE -> AvelWorldPhase.TERRAIN_OPAQUE;
            case BLOCK_ENTITIES -> AvelWorldPhase.BLOCK_ENTITIES;
            case TERRAIN_TRANSLUCENT, TRIPWIRE -> AvelWorldPhase.TERRAIN_TRANSLUCENT;
            default -> AvelWorldPhase.ENTITIES;
        };
    }

    private static void popModelView() {
//#if MC >= 1.21.1
        RenderSystem.getModelViewStack().popMatrix();
//#else
        //$$ RenderSystem.getModelViewStack().popPose();
//#endif
        RenderSystem.applyModelViewMatrix();
    }

    private record SortedRegistration(AvelPhaseRenderer.Registration registration, double sortKey) {
    }

    private final class DrawContext implements AvelPhaseRenderer.Context {
        private final PoseStack poseStack = new PoseStack();
        private final Matrix4f projection = new Matrix4f();
        private AvelPhaseRenderer.Registration registration;
        private AvelPhase phase;
        private AvelTranslucentLayer layer;
        private Camera camera;
        private float partialTick;
        private boolean isShadowPass;
        private int translucentDepthTexture;

        void prepareMain(AvelPhaseRenderer.Registration registration, AvelPhase phase, AvelTranslucentLayer layer, AvelFrameInput frameInput, int translucentDepthTexture) {
            prepare(registration, phase, layer, frameInput.camera, frameInput.modelView, frameInput.projection);
            this.partialTick = frameInput.partialTick;
            this.isShadowPass = false;
            this.translucentDepthTexture = translucentDepthTexture;
        }

        void prepareShadow(AvelPhaseRenderer.Registration registration, Camera camera, Matrix4fc shadowModelView, Matrix4fc projection) {
            AvelPhase phase = registration.phase() != null ? registration.phase() : AvelPhase.TERRAIN_TRANSLUCENT;
            prepare(registration, phase, registration.translucentLayer(), camera, shadowModelView, projection);
            this.partialTick = AvelWorldFrame.frameInput().partialTick;
            this.isShadowPass = true;
            this.translucentDepthTexture = NO_TEXTURE;
        }

        private void prepare(AvelPhaseRenderer.Registration registration, AvelPhase phase, AvelTranslucentLayer layer, Camera camera, Matrix4fc modelView, Matrix4fc projection) {
            this.registration = registration;
            this.phase = phase;
            this.layer = layer;
            this.camera = camera;
            this.projection.set(projection);
            this.poseStack.setIdentity();
            this.poseStack.last().pose().set(modelView);
            this.poseStack.last().normal().set(modelView);
        }

        @Override
        public AvelPhase phase() {
            return this.phase;
        }

        @Override
        public AvelTranslucentLayer translucentLayer() {
            return this.layer;
        }

        @Override
        public AvelProgramFamily family() {
            return this.registration.family();
        }

        @Override
        public float partialTick() {
            return this.partialTick;
        }

        @Override
        public Camera camera() {
            return this.camera;
        }

        @Override
        public PoseStack poseStack() {
            return this.poseStack;
        }

        @Override
        public Matrix4fc projection() {
            return this.projection;
        }

        @Override
        public MultiBufferSource bufferSource() {
            return buffers();
        }

        @Override
        public boolean isShadowPass() {
            return this.isShadowPass;
        }

        @Override
        public int translucentDepthTexture() {
            return this.translucentDepthTexture;
        }
    }

//#if MC >= 1.21.1
    private static void pushIdentityModelView() {
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.identity();
        RenderSystem.applyModelViewMatrix();
    }
//#else
    //$$ private static void pushIdentityModelView() {
        //$$ PoseStack modelViewStack = RenderSystem.getModelViewStack();
        //$$ modelViewStack.pushPose();
        //$$ modelViewStack.setIdentity();
        //$$ RenderSystem.applyModelViewMatrix();
    //$$ }
//#endif
}
//#endif
