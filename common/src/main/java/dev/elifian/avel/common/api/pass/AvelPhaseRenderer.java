package dev.elifian.avel.common.api.pass;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.Objects;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

/**
 * Mod geometry drawn inside a gbuffers phase of the pack, shaded by the pack program of a chosen
 * AvelProgramFamily: beams, holograms, portals or debris land in the pack's G-buffer (and optionally its shadow
 * map) like vanilla geometry of that family. Draws through Context.bufferSource() use the selected pack program.
 *
 * Register ordinary geometry for a phase, or use a translucent registration to order it against water and other
 * mods. A renderer that throws is unregistered and reported.
 */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface AvelPhaseRenderer {
    void draw(Context context);

    interface Context {
        /** Phase the draw belongs to; translucent layers report the phase they draw in. */
        AvelPhase phase();

        /** Layer of a translucent registration, or null. */
        AvelTranslucentLayer translucentLayer();

        AvelProgramFamily family();

        float partialTick();

        Camera camera();

        /**
         * Pose for camera-relative world geometry: translate by worldPos - camera.getPosition() before drawing.
         * In the main pass it holds the view rotation, in the shadow pass the shadow model-view.
         */
        PoseStack poseStack();

        /** Projection of the pass (the pack's shadow projection in the shadow pass). */
        Matrix4fc projection();

        MultiBufferSource bufferSource();

        boolean isShadowPass();

//#if MC >= 26.3
        //$$ /**
         //$$ * Collector whose submits Avel draws in the renderer's phase through the family's pack program. Avel calls
         //$$ * draw before the world pass starts and replays the submits when the phase ends.
         //$$ */
//$$
        //$$ /**
         //$$ * Copy of the pack's depth (depthtex0) taken right before this renderer draws, with water and earlier
         //$$ * translucent layers included; null unless the registration asked for it with
         //$$ * Registration.readingTranslucentDepth() or in the shadow pass. Sample it in custom pipelines for soft
         //$$ * edges, refraction or depth fades against water.
         //$$ */
        //$$ ChaosGpuTexture translucentDepthTexture();
//#else
        /** Buffers flushed by Avel after .draw returns, through the family's pack program. */

        /**
         * GL texture name of a copy of the pack's depth (depthtex0) taken right before this renderer, with
         * water and earlier translucent layers included; 0 unless the registration asked for it with
         * Registration.readingTranslucentDepth() or in the shadow pass. Bind it in custom shaders or through a
         * AvelShaderInjection sampler for soft edges, refraction or depth fades against water.
         */
        int translucentDepthTexture();
//#endif
    }

    /** Sink for the world-space boxes a shadow caster draws into this frame. */
    interface ShadowBoxes {
        /** Adds box grown by margin on every side. */
        void addBox(AABB box, double margin);

        /** Adds the box between the corners, minimum first. */
        void addBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);

        /** The caster draws somewhere the boxes do not describe. */
        void markUnbounded();
    }

    /** Reports every region a shadow caster draws into each frame so the pack's cached shadow map only redraws there. */
    @FunctionalInterface
    interface ShadowBounds {
        void collect(ShadowBoxes boxes);
    }

    /**
     * Where and how an AvelPhaseRenderer draws: a gbuffers phase or a translucent layer, the pack program
     * family, shadow casting, ordering and depth access. Immutable; with methods return copies.
     */
    record Registration(String owner, AvelPhase phase, AvelTranslucentLayer translucentLayer, AvelProgramFamily family, AvelPhaseRenderer renderer, boolean castsShadow, DoubleSupplier sortKey, boolean readsTranslucentDepth, ShadowBounds shadowBounds) {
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
                throw new IllegalArgumentException(phase + " draws no geometry; use AvelProgramControl passes");
            }
        }

        /** Draws at the end of phase (after its vanilla geometry), shaded by family. */
        public static Registration inPhase(String owner, AvelPhase phase, AvelProgramFamily family, AvelPhaseRenderer renderer) {
            return new Registration(owner, Objects.requireNonNull(phase, "phase"), null, family, renderer, false, UNSORTED, false, null);
        }

        /** Draws translucent geometry in layer, shaded by family (usually WATER/BLOCK). */
        public static Registration translucent(String owner, AvelTranslucentLayer layer, AvelProgramFamily family, AvelPhaseRenderer renderer) {
            return new Registration(owner, null, Objects.requireNonNull(layer, "layer"), family, renderer, false, UNSORTED, false, null);
        }

        /** Also draws into the pack's shadow map (with Context.isShadowPass() true). */
        public Registration castingShadow() {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer, true, this.sortKey, this.readsTranslucentDepth, this.shadowBounds);
        }

        /**
         * Orders renderers of the same phase or layer: higher keys draw first, read once per frame. Use the distance
         * from the camera for back-to-front translucency.
         */
        public Registration sortedBy(DoubleSupplier key) {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer, this.castsShadow, key, this.readsTranslucentDepth, this.shadowBounds);
        }

        /** Requests Context.translucentDepthTexture() (one depth copy per renderer and frame). */
        public Registration readingTranslucentDepth() {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer, this.castsShadow, this.sortKey, true, this.shadowBounds);
        }

        /**
         * Declares where a shadow caster draws: bounds runs once per shadow frame and must add a box for everything the
         * renderer draws, anything outside them keeps stale pixels in the cached shadow map. Without bounds a caster is
         * assumed to draw anywhere and the whole map is restored every frame.
         */
        public Registration boundedBy(ShadowBounds bounds) {
            return new Registration(this.owner, this.phase, this.translucentLayer, this.family, this.renderer, this.castsShadow, this.sortKey, this.readsTranslucentDepth, Objects.requireNonNull(bounds, "bounds"));
        }

        private static boolean isGeometryPhase(AvelPhase phase) {
            return phase != AvelPhase.DEFERRED && phase != AvelPhase.COMPOSITE && phase != AvelPhase.FINAL;
        }
    }
}
