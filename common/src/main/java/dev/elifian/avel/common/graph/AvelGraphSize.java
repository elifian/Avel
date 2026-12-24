package dev.elifian.avel.common.graph;

/** Size policy of a resource, resolved by the executor each time the render or screen size changes. */
public sealed interface AvelGraphSize permits AvelGraphSize.Render, AvelGraphSize.Screen, AvelGraphSize.Scaled, AvelGraphSize.Fixed, AvelGraphSize.ShadowMap {
    Render RENDER = new Render();
    Screen SCREEN = new Screen();

    /** Scene render size, after render scale. */
    record Render() implements AvelGraphSize {
    }

    /** Output size, which differs from the render size while upscaling. */
    record Screen() implements AvelGraphSize {
    }

    /** Fraction of the render size per axis, rounded to whole pixels and at least one pixel. */
    record Scaled(float x, float y, Rounding rounding) implements AvelGraphSize {
        public Scaled(float x, float y) {
            this(x, y, Rounding.NEAREST);
        }

        public int width(int renderWidth) {
            return extent(renderWidth, this.x);
        }

        public int height(int renderHeight) {
            return extent(renderHeight, this.y);
        }

        private int extent(int renderExtent, float scale) {
            float exact = Math.max(1, renderExtent) * scale;
            int rounded = this.rounding == Rounding.NEAREST ? Math.round(exact) : (int) exact;
            return Math.max(1, rounded);
        }
    }

    enum Rounding {
        NEAREST,
        /** Toward zero, as Iris sizes images that follow the render size. */
        DOWN
    }

    /** Pixel size; depth is 1 for everything but 3D textures. */
    record Fixed(int width, int height, int depth) implements AvelGraphSize {
    }

    /** Resolution of the named shadow view. */
    record ShadowMap(String view) implements AvelGraphSize {
    }
}
