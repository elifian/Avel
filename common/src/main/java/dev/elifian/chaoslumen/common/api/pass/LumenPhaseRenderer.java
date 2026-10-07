package dev.elifian.chaoslumen.common.api.pass;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import java.util.Objects;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4fc;

/**
 * Mod geometry drawn inside a gbuffers phase of the pack, shaded by the pack program of a chosen
 * {@link LumenProgramFamily}: beams, holograms, portals or debris land in the pack's G-buffer (and optionally its shadow
 * map) like vanilla geometry of that family, on any pack. Everything drawn through {@link Context#bufferSource()} and
 * every vanilla {@code ShaderInstance} draw issued during {@link #draw} uses the family's pack program for the phase.
 *
 * <p>Register with {@code LumenApi.registerPhaseRenderer(Registration.inPhase(owner, LumenPhase.ENTITIES,
 * LumenProgramFamily.ENTITIES, renderer))}; translucent geometry uses
 * {@link Registration#translucent(String, LumenTranslucentLayer, LumenProgramFamily, LumenPhaseRenderer)} to be ordered
 * against water and other mods. A renderer that throws is unregistered and reported.</p>
 */
@FunctionalInterface
public interface LumenPhaseRenderer {
    /** Draws the mod geometry for this frame (or shadow pass); render thread. */
    void draw(Context context);

    /** Frame state handed to {@link #draw}. */
    interface Context {
        /** Phase the draw belongs to; translucent layers report the phase they draw in. */
        LumenPhase phase();

        /** Layer of a translucent registration, or {@code null}. */
        LumenTranslucentLayer translucentLayer();

        /** Pack program family shading the draw. */
        LumenProgramFamily family();

        /** Partial tick of the frame. */
        float partialTick();

        /** Main camera of the frame. */
        Camera camera();

        /**
         * Pose for camera-relative world geometry: translate by {@code worldPos - camera.getPosition()} before drawing.
         * In the main pass it holds the view rotation, in the shadow pass the shadow model-view.
         */
        PoseStack poseStack();

        /** Projection of the pass (the pack's shadow projection in the shadow pass). */
        Matrix4fc projection();

        /** Buffers flushed by ChaosLumen after {@link #draw} returns, through the family's pack program. */
        MultiBufferSource bufferSource();

        /** Whether this draw renders into the pack's shadow map. */
        boolean isShadowPass();

        /**
         * GL texture name of a copy of the pack's depth ({@code depthtex0}) taken right before this renderer, with
         * water and earlier translucent layers included; {@code 0} unless the registration asked for it with
         * {@link Registration#readingTranslucentDepth()} or in the shadow pass. Bind it in custom shaders or through a
         * {@code LumenShaderInjection} sampler for soft edges, refraction or depth fades against water.
         */
        int translucentDepthTexture();
    }

    /**
     * Where and how a {@link LumenPhaseRenderer} draws: a gbuffers phase or a translucent layer, the pack program
     * family, shadow casting, ordering and depth access. Immutable; {@code with} methods return copies.
     */
    record Registration(String owner, LumenPhase phase, LumenTranslucentLayer translucentLayer,
            LumenProgramFamily family, LumenPhaseRenderer renderer, boolean castsShadow, DoubleSupplier sortKey,
            boolean readsTranslucentDepth) {
        private static final DoubleSupplier UNSORTED = () -> 0.0;

        public Registration {
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(family, "family");
            Objects.requireNonNull(renderer, "renderer");
            Objects.requireNonNull(sortKey, "sortKey");
            if ((phase == null) == (translucentLayer == null)) {
                throw new IllegalArgumentException("A phase renderer needs exactly one of phase or translucent layer");
            }
            if (phase != null && !isGeometryPhase(phase)) {
                throw new IllegalArgumentException(phase + " draws no geometry; use LumenProgramControl passes");
            }
        }

        /** Draws at the end of {@code phase} (after its vanilla geometry), shaded by {@code family}. */
        public static Registration inPhase(String owner, LumenPhase phase, LumenProgramFamily family,
                LumenPhaseRenderer renderer) {
            return new Registration(owner, Objects.requireNonNull(phase, "phase"), null, family, renderer, false,
                    UNSORTED, false);
        }

        /** Draws translucent geometry in {@code layer}, shaded by {@code family} (usually {@code WATER}/{@code BLOCK}). */
        public static Registration translucent(String owner, LumenTranslucentLayer layer, LumenProgramFamily family,
                LumenPhaseRenderer renderer) {
            return new Registration(owner, null, Objects.requireNonNull(layer, "layer"), family, renderer, false,
                    UNSORTED, false);
        }

        /** Also draws into the pack's shadow map (with {@link Context#isShadowPass()} true). */
        public Registration castingShadow() {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer, true,
                    this.sortKey, this.readsTranslucentDepth);
        }

        /**
         * Orders renderers of the same phase or layer: higher keys draw first, read once per frame. Use the distance
         * from the camera for back-to-front translucency.
         */
        public Registration sortedBy(DoubleSupplier key) {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer,
                    this.castsShadow, key, this.readsTranslucentDepth);
        }

        /** Requests {@link Context#translucentDepthTexture()} (one depth copy per renderer and frame). */
        public Registration readingTranslucentDepth() {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer,
                    this.castsShadow, this.sortKey, true);
        }

        private static boolean isGeometryPhase(LumenPhase phase) {
            return phase != LumenPhase.DEFERRED && phase != LumenPhase.COMPOSITE && phase != LumenPhase.FINAL;
        }
    }
}
