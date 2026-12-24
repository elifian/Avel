package dev.elifian.avel.common.graph;

/** Texture or buffer of a pipeline, addressed by id from node accesses. */
public sealed interface AvelGraphResource permits AvelGraphResource.Texture, AvelGraphResource.Buffer {
    String id();

    Origin origin();

    AvelGraphSize size();

    /** Previous frames kept besides the current one; nodes read them with an access age up to this count. */
    int history();

    AvelGraphClear clear();

    /** Same resource under another id. */
    AvelGraphResource withId(String id);

    /** Same allocation with neutral id, history, clear and origin; equal allocations may share memory. */
    AvelGraphResource allocation();

    /** Reports whether contents outlive the frame: kept, with history, or owned by the host. */
    default boolean isPersistent() {
        return clear() instanceof AvelGraphClear.Keep || clear() instanceof AvelGraphClear.When || history() > 0 || origin() == Origin.HOST;
    }

    enum Origin {
        /** Allocated and cleared by the plan. */
        GRAPH,
        /** Provided by the host, such as the output target or the main depth; never cleared or aliased. */
        HOST
    }

    enum Shape {
        TEXTURE_2D, TEXTURE_3D, CUBE, ARRAY
    }

    /**
     * Texture resource. Depth textures are those whose format starts with {@code DEPTH}.
     *
     * @param layers array layers; 1 for every other shape, a cube has its six faces implicitly
     * @param mipLevels mip levels; 0 for the full chain
     */
    record Texture(String id, Origin origin, Shape shape, String format, AvelGraphSize size, int layers, int mipLevels, int history, AvelGraphClear clear, AvelGraphSampler sampler) implements AvelGraphResource {
        private static final String DEPTH_FORMAT_PREFIX = "DEPTH";
        private static final String NO_ID = "";

        /** Graph-owned 2D texture with one layer and level, no history, cleared to transparent black. */
        public static Texture of(String id, String format, AvelGraphSize size) {
            return new Texture(id, Origin.GRAPH, Shape.TEXTURE_2D, format, size, 1, 1, 0, AvelGraphClear.TRANSPARENT, AvelGraphSampler.LINEAR_CLAMP);
        }

        public boolean isDepth() {
            return this.format.startsWith(DEPTH_FORMAT_PREFIX);
        }

        @Override
        public Texture withId(String id) {
            return new Texture(id, this.origin, this.shape, this.format, this.size, this.layers, this.mipLevels, this.history, this.clear, this.sampler);
        }

        @Override
        public Texture allocation() {
            return new Texture(NO_ID, Origin.GRAPH, this.shape, this.format, this.size, this.layers, this.mipLevels, 0, AvelGraphClear.DONT_CARE, AvelGraphSampler.LINEAR_CLAMP);
        }

        public Texture withOrigin(Origin origin) {
            return new Texture(this.id, origin, this.shape, this.format, this.size, this.layers, this.mipLevels, this.history, this.clear, this.sampler);
        }

        public Texture withShape(Shape shape, int layers) {
            return new Texture(this.id, this.origin, shape, this.format, this.size, layers, this.mipLevels, this.history, this.clear, this.sampler);
        }

        public Texture withFormat(String format) {
            return new Texture(this.id, this.origin, this.shape, format, this.size, this.layers, this.mipLevels, this.history, this.clear, this.sampler);
        }

        public Texture withMipLevels(int mipLevels) {
            return new Texture(this.id, this.origin, this.shape, this.format, this.size, this.layers, mipLevels, this.history, this.clear, this.sampler);
        }

        public Texture withHistory(int history) {
            return new Texture(this.id, this.origin, this.shape, this.format, this.size, this.layers, this.mipLevels, history, this.clear, this.sampler);
        }

        public Texture withClear(AvelGraphClear clear) {
            return new Texture(this.id, this.origin, this.shape, this.format, this.size, this.layers, this.mipLevels, this.history, clear, this.sampler);
        }

        public Texture withSampler(AvelGraphSampler sampler) {
            return new Texture(this.id, this.origin, this.shape, this.format, this.size, this.layers, this.mipLevels, this.history, this.clear, sampler);
        }
    }

    /**
     * Buffer resource of stride bytes per element; the size policy gives the element count, width times height times
     * depth, so a {@link AvelGraphSize.Fixed} size of (n, 1, 1) holds n elements.
     */
    record Buffer(String id, Origin origin, long stride, AvelGraphSize size, int history, AvelGraphClear clear) implements AvelGraphResource {
        private static final String NO_ID = "";

        /** Graph-owned buffer without history whose contents carry over between frames. */
        public static Buffer of(String id, long stride, AvelGraphSize size) {
            return new Buffer(id, Origin.GRAPH, stride, size, 0, AvelGraphClear.KEEP);
        }

        @Override
        public Buffer withId(String id) {
            return new Buffer(id, this.origin, this.stride, this.size, this.history, this.clear);
        }

        @Override
        public Buffer allocation() {
            return new Buffer(NO_ID, Origin.GRAPH, this.stride, this.size, 0, AvelGraphClear.DONT_CARE);
        }

        public Buffer withClear(AvelGraphClear clear) {
            return new Buffer(this.id, this.origin, this.stride, this.size, this.history, clear);
        }
    }
}
