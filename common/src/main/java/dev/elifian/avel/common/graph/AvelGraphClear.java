package dev.elifian.avel.common.graph;

/** What a resource holds when a frame first touches it. */
public sealed interface AvelGraphClear permits AvelGraphClear.Keep, AvelGraphClear.DontCare, AvelGraphClear.Fog, AvelGraphClear.Color, AvelGraphClear.Depth, AvelGraphClear.When {
    Keep KEEP = new Keep();
    DontCare DONT_CARE = new DontCare();
    Fog FOG = new Fog();
    Color TRANSPARENT = new Color(0.0f, 0.0f, 0.0f, 0.0f);

    /** Contents of the previous frame; such a resource never shares memory with another. */
    record Keep() implements AvelGraphClear {
    }

    /** Undefined contents; the first writer overwrites them. */
    record DontCare() implements AvelGraphClear {
    }

    /** The fog color of the frame, for the scene color of packs that draw the sky over it. */
    record Fog() implements AvelGraphClear {
    }

    /**
     * A clear only on frames where the condition holds; other frames keep the previous contents. The resource never
     * shares memory, and the clear never folds into a pass, so it runs right before the first use of the frame.
     *
     * @param clear a {@link Color}, {@link Fog} or {@link Depth} clear
     */
    record When(AvelGraphCondition condition, AvelGraphClear clear) implements AvelGraphClear {
        @Override
        public AvelGraphClear value() {
            return this.clear;
        }
    }

    /** The clear value the frame applies when it clears at all. */
    default AvelGraphClear value() {
        return this;
    }

    /** Constant color; buffers accept only {@link #TRANSPARENT}, which fills them with zeros. */
    record Color(float red, float green, float blue, float alpha) implements AvelGraphClear {
    }

    record Depth(float depth) implements AvelGraphClear {
    }
}
