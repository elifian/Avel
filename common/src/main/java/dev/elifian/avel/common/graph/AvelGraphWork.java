package dev.elifian.avel.common.graph;

import java.util.EnumMap;
import java.util.Map;

/** What a node does when it runs. Programs are resolved by the shader compiler, not by the graph. */
public sealed interface AvelGraphWork permits AvelGraphWork.SceneDraw, AvelGraphWork.Fullscreen, AvelGraphWork.Compute, AvelGraphWork.Copy, AvelGraphWork.Mipmaps, AvelGraphWork.External, AvelGraphWork.Flip {
    Copy COPY = new Copy();
    Mipmaps MIPMAPS = new Mipmaps();
    Flip FLIP = new Flip();

    /**
     * Scene geometry of a view. The host issues it as zero, one or many batches per class, and on the camera view may
     * interleave the batches of all draws of one segment; so attachments are never cleared or discarded by the draw.
     * A draw into a shadow view holds either opaque or {@link AvelGraphGeometry#isTranslucent() translucent} classes,
     * so a copy of the depth without translucents fits between the two. Inside the opaque shadow draw the host also
     * draws its static caster cache and merges it into the attachments; the plan sees only the draw's writes.
     *
     * @param order tie break between draws of one segment that start with the same class
     * @param shaders shader per class; classes without an entry use defaultShader
     * @param subDraws shader and raster per draw kind the host picks by render type; kinds without an entry draw with
     *     the shader of their class and the draw's raster
     */
    record SceneDraw(String view, AvelGraphDrawFilter filter, int order, Map<AvelGraphGeometry, AvelGraphShader> shaders, AvelGraphShader defaultShader, AvelGraphRaster raster, Map<AvelGraphDrawKind, AvelGraphSubDraw> subDraws) implements AvelGraphWork {
        public SceneDraw {
            shaders = Map.copyOf(shaders);
            subDraws = Map.copyOf(subDraws);
        }

        public static SceneDraw of(String view, AvelGraphShader shader, AvelGraphGeometry... geometry) {
            return new SceneDraw(view, AvelGraphDrawFilter.of(geometry), 0, Map.of(), shader, AvelGraphRaster.SCENE, Map.of());
        }

        public AvelGraphShader shaderFor(AvelGraphGeometry geometry) {
            return this.shaders.getOrDefault(geometry, this.defaultShader);
        }

        /** @param kind draw kind the host picked, or null for a batch of the class itself */
        public AvelGraphShader shaderFor(AvelGraphGeometry geometry, AvelGraphDrawKind kind) {
            AvelGraphSubDraw subDraw = kind == null ? null : this.subDraws.get(kind);
            return subDraw != null ? subDraw.shader() : shaderFor(geometry);
        }

        /** @param kind draw kind the host picked, or null for a batch of the class itself */
        public AvelGraphRaster rasterFor(AvelGraphDrawKind kind) {
            AvelGraphSubDraw subDraw = kind == null ? null : this.subDraws.get(kind);
            return subDraw != null ? subDraw.raster() : this.raster;
        }

        public SceneDraw withSubDraw(AvelGraphDrawKind kind, AvelGraphSubDraw subDraw) {
            Map<AvelGraphDrawKind, AvelGraphSubDraw> changed = new EnumMap<>(AvelGraphDrawKind.class);
            changed.putAll(this.subDraws);
            changed.put(kind, subDraw);
            return new SceneDraw(this.view, this.filter, this.order, this.shaders, this.defaultShader, this.raster, changed);
        }
    }

    /** @param isWindowed whether the pass runs once per region window of the frame instead of once over the whole frame */
    record Fullscreen(AvelGraphShader shader, AvelGraphRaster raster, AvelGraphViewport viewport, boolean isWindowed) implements AvelGraphWork {
        public static Fullscreen of(AvelGraphShader shader) {
            return new Fullscreen(shader, AvelGraphRaster.SCREEN, AvelGraphViewport.FULL, false);
        }
    }

    record Compute(AvelGraphShader shader, AvelGraphDispatch dispatch) implements AvelGraphWork {
    }

    /** Copies its {@link AvelGraphUsage#COPY_SOURCE} access into its {@link AvelGraphUsage#COPY_TARGET} access. */
    record Copy() implements AvelGraphWork {
    }

    /** Generates the mip chain of its {@link AvelGraphUsage#MIPMAP} access from level 0. */
    record Mipmaps() implements AvelGraphWork {
    }

    /**
     * Effect registered by a mod under effect; it touches only the resources the node declares. Its attachments are
     * the targets of the render pass it opens itself, with its own raster state.
     */
    record External(String effect) implements AvelGraphWork {
    }

    /**
     * Only flips the texture pairs its {@link AvelGraphPin.Classic} pin lists, like the flips a classic pass group
     * performs before its first pass. Being a node of its own, it keeps its place when the passes around it are
     * disabled, removed or replaced.
     */
    record Flip() implements AvelGraphWork {
    }
}
