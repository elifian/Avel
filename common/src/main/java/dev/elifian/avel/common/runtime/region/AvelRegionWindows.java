package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Region windows of the current frame: the screen rectangles mods drew a region view into, each with the frame uniform
 * words its view changed. A windowed fullscreen step replays over them: once inside each band outside every window,
 * then per window with the window's uniforms swapped in, or with its previous contents carried over when the owner's
 * policy skips the pass there.
 *
 * <p>Render thread only. Windows and bands are pooled; a frame with no more windows than an earlier one allocates
 * only the uniform delta of each window.
 */
public final class AvelRegionWindows {
    private static final int RECT = 4;

    /** The frame the windows belong to: the owners' pass policies and the view swaps of a replay. */
    public interface Host {
        /** Whether the owner of a window leaves a pass out inside it. */
        boolean skips(String owner, String pass);

        /** Uploads the frame uniforms a window's view wrote over the main view's, for a replay inside the window. */
        void enterWindow();

        /** Uploads the main view's frame uniforms again, after a replay inside a window or when the open one closes. */
        void exitWindow();
    }

    /** What a windowed step does per rectangle; the recorder in play, a recording fake in tests. */
    public interface Replay {
        /** Draws the step scissored to the rectangle, its fragments kept where mask says. */
        void draw(int x, int y, int width, int height, Mask mask);

        /** Copies the read side of every pair the step flips into the write side, inside the rectangle. */
        void carryOver(int x, int y, int width, int height);
    }

    /** Which fragments of a shaped window a draw keeps, by the window's mask depth. */
    public enum Mask {
        /** No mask: the whole rectangle. */
        NONE,
        /** The shape of the window only. */
        INSIDE,
        /** The rectangle around the shape, which shows the main view. */
        OUTSIDE
    }

    private final AvelFrameWriter frame;
    private final Host host;
    private final ByteBuffer base = ByteBuffer.allocateDirect(AvelFrameLayout.SIZE).order(ByteOrder.nativeOrder());
    private final ByteBuffer uniforms = ByteBuffer.allocateDirect(AvelFrameLayout.SIZE).order(ByteOrder.nativeOrder());
    private final List<Window> windows = new ArrayList<>();
    private int windowCount;
    private int[] bands = new int[RECT * 4];
    private int bandCount = -1;
    private int[] edges = new int[4];
    private int bandWidth;
    private int bandHeight;
    private Window open;
    private @Nullable ChaosGpuTexture maskDepth;

    public AvelRegionWindows(AvelFrameWriter frame, Host host) {
        this.frame = frame;
        this.host = host;
    }

    /** Forgets the windows of the previous frame; called when a frame begins. */
    public void reset() {
        this.windowCount = 0;
        this.bandCount = -1;
    }

    public boolean isOpen() {
        return this.open != null;
    }

    public int count() {
        return this.windowCount;
    }

    /** Starts a window and remembers the frame uniforms as they were before its view wrote its own. */
    public void open(String owner, int x, int y, int width, int height) {
        if (this.windowCount == this.windows.size()) this.windows.add(new Window());
        Window window = this.windows.get(this.windowCount);
        window.owner = owner;
        window.x = x;
        window.y = y;
        window.width = width;
        window.height = height;
        window.isShaped = false;
        this.open = window;
        this.base.put(0, this.frame.buffer(), 0, AvelFrameLayout.SIZE);
    }

    /** Remembers the uniforms the open window's view wrote; fog words are taken live when the window closes. */
    public void markUniformsWritten() {
        this.uniforms.put(0, this.frame.buffer(), 0, AvelFrameLayout.SIZE);
    }

    /**
     * Marks the open window as shaped: replays mask its rectangle by maskDepth, a render-sized depth texture that is
     * near inside the shape and far around it; every shaped window of a frame writes its own rectangle of the same one.
     */
    public void markShaped(ChaosGpuTexture maskDepth) {
        this.open.isShaped = true;
        this.maskDepth = maskDepth;
    }

    /** Returns the mask depth of the shaped windows; set once any window of the frame is shaped. */
    public @Nullable ChaosGpuTexture maskDepth() {
        return this.maskDepth;
    }

    /** Ends the open window, puts the frame uniforms back to the main view and keeps the window's difference. */
    public void close() {
        Window window = this.open;
        window.delta = AvelFrameDelta.between(this.base, this.uniforms, this.frame.buffer());
        window.delta.revertToBase(this.frame);
        this.host.exitWindow();
        this.open = null;
        this.windowCount++;
        this.bandCount = -1;
    }

    /**
     * Replays one windowed step over the windows of this frame, in a target of the given size: the bands outside every
     * window first, then each window. Nothing runs when there are no windows; the caller draws the step whole then.
     */
    public void replay(String pass, int width, int height, Replay replay) {
        int bandCount = bands(width, height);
        for (int i = 0; i < bandCount; i++) {
            int offset = i * RECT;
            replay.draw(this.bands[offset], this.bands[offset + 1], this.bands[offset + 2], this.bands[offset + 3], Mask.NONE);
        }
        for (int i = 0; i < this.windowCount; i++) {
            Window window = this.windows.get(i);
            if (this.host.skips(window.owner, pass)) {
                replay.carryOver(window.x, window.y, window.width, window.height);
            } else {
                window.delta.apply(this.frame);
                this.host.enterWindow();
                replay.draw(window.x, window.y, window.width, window.height, window.isShaped ? Mask.INSIDE : Mask.NONE);
                window.delta.restore(this.frame);
                this.host.exitWindow();
            }
            if (window.isShaped) replay.draw(window.x, window.y, window.width, window.height, Mask.OUTSIDE);
        }
    }

    /** Splits the target into horizontal bands at every window edge and keeps the parts of each band no window covers. */
    private int bands(int width, int height) {
        if (this.bandCount >= 0 && this.bandWidth == width && this.bandHeight == height) return this.bandCount;
        int edgeCount = 2 + 2 * this.windowCount;
        if (this.edges.length < edgeCount) this.edges = new int[edgeCount];
        this.edges[0] = 0;
        this.edges[1] = height;
        for (int i = 0; i < this.windowCount; i++) {
            Window window = this.windows.get(i);
            this.edges[2 + 2 * i] = window.y;
            this.edges[3 + 2 * i] = window.y + window.height;
        }
        Arrays.sort(this.edges, 0, edgeCount);
        this.bandCount = 0;
        for (int i = 0; i + 1 < edgeCount; i++) {
            if (this.edges[i] != this.edges[i + 1]) addBand(this.edges[i], this.edges[i + 1], width);
        }
        this.bandWidth = width;
        this.bandHeight = height;
        return this.bandCount;
    }

    /** Adds the parts of [0, width) x [bottom, top) left of, between and right of the windows crossing the band. */
    private void addBand(int bottom, int top, int width) {
        int cursor = 0;
        while (cursor < width) {
            Window next = null;
            for (int i = 0; i < this.windowCount; i++) {
                Window window = this.windows.get(i);
                boolean crosses = window.y < top && window.y + window.height > bottom && window.x + window.width > cursor;
                if (crosses && (next == null || window.x < next.x)) next = window;
            }
            int end = next == null ? width : Math.min(Math.max(next.x, cursor), width);
            if (end > cursor) addRect(cursor, bottom, end - cursor, top - bottom);
            if (next == null) return;
            cursor = Math.max(cursor, next.x + next.width);
        }
    }

    private void addRect(int x, int y, int width, int height) {
        int offset = this.bandCount * RECT;
        if (this.bands.length < offset + RECT) this.bands = Arrays.copyOf(this.bands, this.bands.length * 2);
        this.bands[offset] = x;
        this.bands[offset + 1] = y;
        this.bands[offset + 2] = width;
        this.bands[offset + 3] = height;
        this.bandCount++;
    }

    private static final class Window {
        private String owner;
        private int x;
        private int y;
        private int width;
        private int height;
        private boolean isShaped;
        private AvelFrameDelta delta;
    }
}
