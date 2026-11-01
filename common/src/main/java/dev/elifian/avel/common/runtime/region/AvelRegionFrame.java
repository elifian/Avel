package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.program.AvelUniformBlocks;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

public final class AvelRegionFrame {
    private final AvelFrameWriter frame;
    private final AvelUniformBlocks uniformBlocks;
    private final AvelTargets targets;
    private final ByteBuffer base = ByteBuffer.allocateDirect(AvelFrameLayout.SIZE).order(ByteOrder.nativeOrder());
    private final ByteBuffer uniforms = ByteBuffer.allocateDirect(AvelFrameLayout.SIZE).order(ByteOrder.nativeOrder());
    private final List<Window> windows = new ArrayList<>();
    private final List<int[]> outsideRects = new ArrayList<>();
    private int[] openRect;
    private String openOwner;
    private boolean isOpenShaped;
    private ChaosGpuTexture maskDepth;
    private boolean hasOutsideRects;
    private AvelStage groupStage;

    public AvelRegionFrame(AvelUniformBlocks uniformBlocks, AvelTargets targets) {
        this.frame = uniformBlocks.frame();
        this.uniformBlocks = uniformBlocks;
        this.targets = targets;
    }

    public static final class Window {
        private final String owner;
        private final int[] rect;
        private final AvelFrameDelta delta;
        private final boolean isShaped;

        private Window(String owner, int[] rect, AvelFrameDelta delta, boolean isShaped) {
            this.owner = owner;
            this.rect = rect;
            this.delta = delta;
            this.isShaped = isShaped;
        }

        public boolean isShaped() {
            return this.isShaped;
        }

        public int x() {
            return this.rect[0];
        }

        public int y() {
            return this.rect[1];
        }

        public int width() {
            return this.rect[2];
        }

        public int height() {
            return this.rect[3];
        }
    }

    public void reset() {
        this.windows.clear();
        this.hasOutsideRects = false;
    }

    public boolean isOpen() {
        return this.openRect != null;
    }

    public int windowCount() {
        return this.windows.size();
    }

    public void open(String owner, int[] rect) {
        this.openRect = rect;
        this.openOwner = owner;
        this.base.clear();
        this.base.put(0, this.frame.buffer(), 0, AvelFrameLayout.SIZE);
        this.targets.setEmptyShadows(true);
    }

    public void markShaped(ChaosGpuTexture maskDepth) {
        this.isOpenShaped = true;
        this.maskDepth = maskDepth;
    }

    public ChaosGpuTexture maskDepth() {
        return this.maskDepth;
    }

    public void markUniformsWritten() {
        this.uniforms.clear();
        this.uniforms.put(0, this.frame.buffer(), 0, AvelFrameLayout.SIZE);
    }

    public void close() {
        AvelFrameDelta delta = AvelFrameDelta.between(this.base, this.uniforms, this.frame.buffer());
        delta.revertToBase(this.frame);
        this.uniformBlocks.uploadFrameChanges();
        this.windows.add(new Window(this.openOwner, this.openRect, delta, this.isOpenShaped));
        this.hasOutsideRects = false;
        this.openRect = null;
        this.openOwner = null;
        this.isOpenShaped = false;
        this.targets.setEmptyShadows(false);
    }

    public void enterGroup(AvelStage stage) {
        this.groupStage = stage;
    }

    public boolean isInRegionGroup() {
        return this.groupStage != null && !this.windows.isEmpty();
    }

    public List<Window> windows() {
        return this.windows;
    }

    public boolean skips(Window window, String pass) {
        return AvelRuntimeManager.get().regions().skipsInRegion(window.owner, pass, this.groupStage);
    }

    public void swapIn(Window window) {
        window.delta.apply(this.frame);
        this.uniformBlocks.uploadFrameChanges();
        this.targets.setEmptyShadows(true);
    }

    public void swapOut(Window window) {
        window.delta.restore(this.frame);
        this.uniformBlocks.uploadFrameChanges();
        this.targets.setEmptyShadows(false);
    }

    public List<int[]> outside(int width, int height) {
        if (this.hasOutsideRects) return this.outsideRects;
        this.outsideRects.clear();
        TreeSet<Integer> edges = new TreeSet<>();
        edges.add(0);
        edges.add(height);
        for (Window window : this.windows) {
            edges.add(window.y());
            edges.add(window.y() + window.height());
        }
        Integer[] bounds = edges.toArray(new Integer[0]);
        for (int i = 0; i + 1 < bounds.length; i++) addBandRects(bounds[i], bounds[i + 1], width);
        this.hasOutsideRects = true;
        return this.outsideRects;
    }

    private void addBandRects(int bottom, int top, int width) {
        List<Window> covering = new ArrayList<>();
        for (Window window : this.windows) if (window.y() < top && window.y() + window.height() > bottom) covering.add(window);
        covering.sort(Comparator.comparingInt(Window::x));
        int cursor = 0;
        for (Window window : covering) {
            if (window.x() > cursor) this.outsideRects.add(new int[] {cursor, bottom, window.x() - cursor, top - bottom});
            cursor = Math.max(cursor, window.x() + window.width());
        }
        if (cursor < width) this.outsideRects.add(new int[] {cursor, bottom, width - cursor, top - bottom});
    }
}
