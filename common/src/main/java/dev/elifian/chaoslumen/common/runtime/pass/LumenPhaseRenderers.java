package dev.elifian.chaoslumen.common.runtime.pass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.pass.LumenPhase;
import dev.elifian.chaoslumen.common.api.pass.LumenPhaseRenderer;
import dev.elifian.chaoslumen.common.api.pass.LumenTranslucentLayer;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.hook.LumenFrameHooks;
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
//#if MC >= 1.21.1
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.joml.Matrix4fStack;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif

public final class LumenPhaseRenderers {
    private static final int BUFFER_BYTES = 1 << 18;
    private static final int NO_TEXTURE = 0;

    private final Consumer<String> problemReporter;
    private final List<LumenPhaseRenderer.Registration> registrations = new ArrayList<>();
    private final Map<LumenPhase, List<LumenPhaseRenderer.Registration>> byPhase = new EnumMap<>(LumenPhase.class);
    private final Map<LumenTranslucentLayer, List<LumenPhaseRenderer.Registration>> byLayer =
            new EnumMap<>(LumenTranslucentLayer.class);
    private final DrawContext context = new DrawContext();
    private final Matrix4f shadowProjection = new Matrix4f();
    private List<LumenPhaseRenderer.Registration> shadowCasters = List.of();
    private MultiBufferSource.BufferSource bufferSource;
    private boolean hasDrawnLastLayer;

    public LumenPhaseRenderers(Consumer<String> problemReporter) {
        this.problemReporter = problemReporter;
    }

    public void register(LumenPhaseRenderer.Registration registration) {
        Objects.requireNonNull(registration, "registration");
        if (!this.registrations.contains(registration)) {
            this.registrations.add(registration);
            rebuildLookups();
        }
    }

    public void unregister(LumenPhaseRenderer.Registration registration) {
        if (this.registrations.remove(registration)) {
            rebuildLookups();
        }
    }

    boolean isEmpty() {
        return this.registrations.isEmpty();
    }

    public void beginFrame() {
        this.hasDrawnLastLayer = false;
    }

    public void phaseEnding(LumenPhase ending, LumenPhase next) {
        if (ending == null || this.registrations.isEmpty()) {
            return;
        }
        drawAll(this.byPhase.get(ending), ending, null);
        if (ending == LumenPhase.TERRAIN_TRANSLUCENT) {
            drawAll(this.byLayer.get(LumenTranslucentLayer.AFTER_WATER), ending, LumenTranslucentLayer.AFTER_WATER);
        }
        if (isLeavingWorldTranslucents(ending, next) && !this.hasDrawnLastLayer) {
            this.hasDrawnLastLayer = true;
            drawAll(this.byLayer.get(LumenTranslucentLayer.LAST), ending, LumenTranslucentLayer.LAST);
        }
    }

    public void phaseEntered(LumenPhase entered) {
        if (entered == LumenPhase.TERRAIN_TRANSLUCENT && !this.registrations.isEmpty()) {
            drawAll(this.byLayer.get(LumenTranslucentLayer.BEFORE_WATER), entered,
                    LumenTranslucentLayer.BEFORE_WATER);
        }
    }

    public void drawShadowCasters(boolean isTranslucentPass, Camera camera, Matrix4fc shadowModelView,
            Matrix4fc projection, Consumer<LumenWorldPhase> enterShadowPhase) {
        if (this.shadowCasters.isEmpty()) {
            return;
        }
        for (LumenPhaseRenderer.Registration registration : sortedThisFrame(this.shadowCasters)) {
            boolean isTranslucent = registration.translucentLayer() != null;
            if (isTranslucent != isTranslucentPass) {
                continue;
            }
            enterShadowPhase.accept(shadowPhaseOf(registration));
            this.context.prepareShadow(registration, camera, shadowModelView, projection);
            drawWithShadowMatrices(registration, projection);
        }
    }

    private static boolean isLeavingWorldTranslucents(LumenPhase ending, LumenPhase next) {
        boolean isWorldTranslucentPhase = ending.ordinal() >= LumenPhase.TERRAIN_TRANSLUCENT.ordinal()
                && ending != LumenPhase.HAND_TRANSLUCENT;
        boolean isLeavingThem = next == null || next == LumenPhase.HAND_TRANSLUCENT
                || next == LumenPhase.COMPOSITE || next == LumenPhase.FINAL;
        return isWorldTranslucentPhase && isLeavingThem;
    }

    private void drawAll(List<LumenPhaseRenderer.Registration> renderers, LumenPhase phase,
            LumenTranslucentLayer layer) {
        if (renderers == null || renderers.isEmpty()) {
            return;
        }
        LumenFrameInput frameInput = LumenFrameHooks.frameInput();
        if (frameInput.camera == null) {
            return;
        }
        for (LumenPhaseRenderer.Registration registration : sortedThisFrame(renderers)) {
            int translucentDepth = registration.readsTranslucentDepth()
                    ? LumenWorld.runtime().copyTranslucentDepth() : NO_TEXTURE;
            this.context.prepareMain(registration, phase, layer, frameInput, translucentDepth);
            drawWithIdentityModelView(registration);
        }
    }

    private void drawWithIdentityModelView(LumenPhaseRenderer.Registration registration) {
        pushIdentityModelView();
        try {
            drawForcingFamily(registration);
        } finally {
            popModelView();
        }
    }

    private void drawWithShadowMatrices(LumenPhaseRenderer.Registration registration, Matrix4fc projection) {
        Matrix4f savedProjection = RenderSystem.getProjectionMatrix();
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(this.shadowProjection.set(projection), VertexSorting.ORTHOGRAPHIC_Z);
        try {
            drawWithIdentityModelView(registration);
        } finally {
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
        }
    }

    private void drawForcingFamily(LumenPhaseRenderer.Registration registration) {
        LumenWorld.runtime().forceDrawFamily(registration.family());
        try {
            registration.renderer().draw(this.context);
            buffers().endBatch();
        } catch (RuntimeException exception) {
            reportFailure(registration, exception);
        } finally {
            LumenWorld.runtime().forceDrawFamily(null);
        }
    }

    private void reportFailure(LumenPhaseRenderer.Registration registration, RuntimeException exception) {
        ChaosLumen.LOGGER.error("Phase renderer of {} failed and was removed", registration.owner(), exception);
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
        List<LumenPhaseRenderer.Registration> casters = new ArrayList<>();
        for (LumenPhaseRenderer.Registration registration : this.registrations) {
            if (registration.phase() != null) {
                this.byPhase.computeIfAbsent(registration.phase(), phase -> new ArrayList<>()).add(registration);
            } else {
                this.byLayer.computeIfAbsent(registration.translucentLayer(), layer -> new ArrayList<>())
                        .add(registration);
            }
            if (registration.castsShadow()) {
                casters.add(registration);
            }
        }
        this.byPhase.replaceAll((phase, renderers) -> List.copyOf(renderers));
        this.byLayer.replaceAll((layer, renderers) -> List.copyOf(renderers));
        this.shadowCasters = List.copyOf(casters);
    }

    private static List<LumenPhaseRenderer.Registration> sortedThisFrame(
            List<LumenPhaseRenderer.Registration> renderers) {
        if (renderers.size() < 2) {
            return renderers;
        }
        List<SortedRegistration> keyed = new ArrayList<>(renderers.size());
        for (LumenPhaseRenderer.Registration registration : renderers) {
            keyed.add(new SortedRegistration(registration, registration.sortKey().getAsDouble()));
        }
        keyed.sort(Comparator.comparingDouble(SortedRegistration::sortKey).reversed());
        List<LumenPhaseRenderer.Registration> sorted = new ArrayList<>(keyed.size());
        for (SortedRegistration sortedRegistration : keyed) {
            sorted.add(sortedRegistration.registration());
        }
        return sorted;
    }

    private static LumenWorldPhase shadowPhaseOf(LumenPhaseRenderer.Registration registration) {
        if (registration.translucentLayer() != null) {
            return LumenWorldPhase.TERRAIN_TRANSLUCENT;
        }
        return switch (registration.phase()) {
            case TERRAIN_OPAQUE -> LumenWorldPhase.TERRAIN_OPAQUE;
            case BLOCK_ENTITIES -> LumenWorldPhase.BLOCK_ENTITIES;
            case TERRAIN_TRANSLUCENT, TRIPWIRE -> LumenWorldPhase.TERRAIN_TRANSLUCENT;
            default -> LumenWorldPhase.ENTITIES;
        };
    }

    private static void pushIdentityModelView() {
//#if MC >= 1.21.1
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.identity();
//#else
        //$$ PoseStack modelViewStack = RenderSystem.getModelViewStack();
        //$$ modelViewStack.pushPose();
        //$$ modelViewStack.setIdentity();
//#endif
        RenderSystem.applyModelViewMatrix();
    }

    private static void popModelView() {
//#if MC >= 1.21.1
        RenderSystem.getModelViewStack().popMatrix();
//#else
        //$$ RenderSystem.getModelViewStack().popPose();
//#endif
        RenderSystem.applyModelViewMatrix();
    }

    private record SortedRegistration(LumenPhaseRenderer.Registration registration, double sortKey) {
    }

    private final class DrawContext implements LumenPhaseRenderer.Context {
        private final PoseStack poseStack = new PoseStack();
        private final Matrix4f projection = new Matrix4f();
        private LumenPhaseRenderer.Registration registration;
        private LumenPhase phase;
        private LumenTranslucentLayer layer;
        private Camera camera;
        private float partialTick;
        private boolean isShadowPass;
        private int translucentDepthTexture;

        void prepareMain(LumenPhaseRenderer.Registration registration, LumenPhase phase, LumenTranslucentLayer layer,
                LumenFrameInput frameInput, int translucentDepthTexture) {
            prepare(registration, phase, layer, frameInput.camera, frameInput.modelView, frameInput.projection);
            this.partialTick = frameInput.partialTick;
            this.isShadowPass = false;
            this.translucentDepthTexture = translucentDepthTexture;
        }

        void prepareShadow(LumenPhaseRenderer.Registration registration, Camera camera, Matrix4fc shadowModelView,
                Matrix4fc projection) {
            LumenPhase phase = registration.phase() != null ? registration.phase() : LumenPhase.TERRAIN_TRANSLUCENT;
            prepare(registration, phase, registration.translucentLayer(), camera, shadowModelView, projection);
            this.partialTick = LumenFrameHooks.frameInput().partialTick;
            this.isShadowPass = true;
            this.translucentDepthTexture = NO_TEXTURE;
        }

        private void prepare(LumenPhaseRenderer.Registration registration, LumenPhase phase,
                LumenTranslucentLayer layer, Camera camera, Matrix4fc modelView, Matrix4fc projection) {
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
        public LumenPhase phase() {
            return this.phase;
        }

        @Override
        public LumenTranslucentLayer translucentLayer() {
            return this.layer;
        }

        @Override
        public LumenProgramFamily family() {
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
}
