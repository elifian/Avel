package dev.elifian.avel.common.graph;

/**
 * How a node touches a resource. The usage decides ordering, ping-pong, barriers and load actions, so a node declares
 * every resource it reads or writes with the narrowest usage that fits.
 */
public enum AvelGraphUsage {
    SAMPLED(true, false, Layout.SHADER_READ, true, true, false),
    STORAGE_READ(true, false, Layout.GENERAL, true, false, true),
    STORAGE_WRITE(false, true, Layout.GENERAL, true, false, true),
    STORAGE_READ_WRITE(true, true, Layout.GENERAL, true, false, true),
    COLOR_ATTACHMENT(false, true, Layout.COLOR_ATTACHMENT, true, false, false),
    DEPTH_ATTACHMENT(true, true, Layout.DEPTH_ATTACHMENT, false, true, false),
    DEPTH_READ(true, false, Layout.DEPTH_READ_ONLY, false, true, false),
    COPY_SOURCE(true, false, Layout.TRANSFER_SOURCE, true, true, true),
    COPY_TARGET(false, true, Layout.TRANSFER_TARGET, true, true, true),
    MIPMAP(true, true, Layout.MIPMAP, true, false, false),
    UNIFORM(true, false, Layout.UNIFORM, false, false, true),
    INDIRECT(true, false, Layout.INDIRECT, false, false, true);

    /** Memory state a resource must be in for a usage; a change of layout needs a barrier even between two reads. */
    public enum Layout {
        SHADER_READ, GENERAL, COLOR_ATTACHMENT, DEPTH_ATTACHMENT, DEPTH_READ_ONLY, TRANSFER_SOURCE, TRANSFER_TARGET, MIPMAP, UNIFORM, INDIRECT
    }

    private final boolean reads;
    private final boolean writes;
    private final Layout layout;
    private final boolean fitsColor;
    private final boolean fitsDepth;
    private final boolean fitsBuffer;

    AvelGraphUsage(boolean reads, boolean writes, Layout layout, boolean fitsColor, boolean fitsDepth, boolean fitsBuffer) {
        this.reads = reads;
        this.writes = writes;
        this.layout = layout;
        this.fitsColor = fitsColor;
        this.fitsDepth = fitsDepth;
        this.fitsBuffer = fitsBuffer;
    }

    /** Reports whether the usage depends on earlier contents; a depth attachment reads through the depth test. */
    public boolean reads() {
        return this.reads;
    }

    public boolean writes() {
        return this.writes;
    }

    public Layout layout() {
        return this.layout;
    }

    public boolean isAttachment() {
        return this.layout == Layout.COLOR_ATTACHMENT || this.layout == Layout.DEPTH_ATTACHMENT || this.layout == Layout.DEPTH_READ_ONLY;
    }

    /** Reports whether a program reaches the resource through a named binding rather than as an attachment or copy. */
    public boolean isBinding() {
        return switch (this) {
            case SAMPLED, STORAGE_READ, STORAGE_WRITE, STORAGE_READ_WRITE, UNIFORM, DEPTH_READ -> true;
            case COLOR_ATTACHMENT, DEPTH_ATTACHMENT, COPY_SOURCE, COPY_TARGET, MIPMAP, INDIRECT -> false;
        };
    }

    /**
     * Reports whether the usage reads through a separate binding, so the node can't write the same texture in the same
     * work: such a pair of accesses ping-pongs between two textures.
     */
    public boolean isSnapshotRead() {
        return this == SAMPLED || this == COPY_SOURCE;
    }

    public boolean fitsColor() {
        return this.fitsColor;
    }

    public boolean fitsDepth() {
        return this.fitsDepth;
    }

    public boolean fitsBuffer() {
        return this.fitsBuffer;
    }

    /** Bit of this usage in the usage masks of plan barriers. */
    public int mask() {
        return 1 << ordinal();
    }

    /** Reports whether a barrier must separate an access with usage previous from a later access with usage next. */
    public static boolean needsBarrier(AvelGraphUsage previous, AvelGraphUsage next) {
        return previous.writes || next.writes || previous.layout != next.layout;
    }
}
