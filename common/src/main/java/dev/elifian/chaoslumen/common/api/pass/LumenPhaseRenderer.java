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
 * LumenProgramFamily: beams, holograms, portals or debris land in the pack's G-buffer (and optionally its shadow
 * map) like vanilla geometry of that family. Draws through Context.bufferSource() use the selected pack program.
 *
 * Register ordinary geometry for a phase, or use a translucent registration to order it against water and other
 * mods. A renderer that throws is unregistered and reported.
 */
@FunctionalInterface
public interface LumenPhaseRenderer {
    void draw(Context context);

    interface Context {
        /** Phase the draw belongs to; translucent layers report the phase they draw in. */
        LumenPhase phase();

        /** Layer of a translucent registration, or null. */
        LumenTranslucentLayer translucentLayer();

        /** Pack program family shading the draw. */
        LumenProgramFamily family();

        /** Partial tick of the frame. */
        float partialTick();

        /** Main camera of the frame. */
        Camera camera();

        /**
         * Pose for camera-relative world geometry: translate by worldPos - camera.getPosition() before drawing.
         * In the main pass it holds the view rotation, in the shadow pass the shadow model-view.
         */
        PoseStack poseStack();

        /** Projection of the pass (the pack's shadow projection in the shadow pass). */
        Matrix4fc projection();

        /** Buffers flushed by ChaosLumen after .draw returns, through the family's pack program. */
        MultiBufferSource bufferSource();

        boolean isShadowPass();

        /**
         * GL texture name of a copy of the pack's depth (depthtex0) taken right before this renderer, with
         * water and earlier translucent layers included; 0 unless the registration asked for it with
         * Registration.readingTranslucentDepth() or in the shadow pass. Bind it in custom shaders or through a
         * LumenShaderInjection sampler for soft edges, refraction or depth fades against water.
         */
        int translucentDepthTexture();
    }

    /**
     * Where and how a LumenPhaseRenderer draws: a gbuffers phase or a translucent layer, the pack program
     * family, shadow casting, ordering and depth access. Immutable; with methods return copies.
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

        /** Draws at the end of phase (after its vanilla geometry), shaded by family. */
        public static Registration inPhase(String owner, LumenPhase phase, LumenProgramFamily family,
                LumenPhaseRenderer renderer) {
            return new Registration(owner, Objects.requireNonNull(phase, "phase"), null, family, renderer, false,
                    UNSORTED, false);
        }

        /** Draws translucent geometry in layer, shaded by family (usually WATER/BLOCK). */
        public static Registration translucent(String owner, LumenTranslucentLayer layer, LumenProgramFamily family,
                LumenPhaseRenderer renderer) {
            return new Registration(owner, null, Objects.requireNonNull(layer, "layer"), family, renderer, false,
                    UNSORTED, false);
        }

        /** Also draws into the pack's shadow map (with Context.isShadowPass() true). */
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

        /** Requests Context.translucentDepthTexture() (one depth copy per renderer and frame). */
        public Registration readingTranslucentDepth() {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer,
                    this.castsShadow, this.sortKey, true);
        }

        private static boolean isGeometryPhase(LumenPhase phase) {
            return phase != LumenPhase.DEFERRED && phase != LumenPhase.COMPOSITE && phase != LumenPhase.FINAL;
        }
    }
}
