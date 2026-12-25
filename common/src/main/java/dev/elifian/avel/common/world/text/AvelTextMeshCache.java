//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.world.text;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

public final class AvelTextMeshCache {
    public static final int HIT = 0;
    public static final int MISS = 1;
    public static final int RECORD = 2;
    public static final Matrix4f IDENTITY = new Matrix4f();

    private static final int OFF = 0;
    private static final int LINES = 1;
    private static final int COMPONENTS = 2;
    private static final int MAX_MESHES = 4096;
    private static final int MAX_SEEN = 1024;
    private static final int MAX_VERTICES = 1 << 20;
    private static final int FIRST_CAPACITY = 256;
    private static final Mesh UNCACHEABLE = new Mesh(new Segment[0], 0, 0);
    private static final Key PROBE = new Key();
    private static final Recorder RECORDER = new Recorder();
    private static final Map<Key, Mesh> MESHES = new LinkedHashMap<>(512, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Mesh> eldest) {
            if (size() <= MAX_MESHES && vertices <= MAX_VERTICES) return false;
            vertices -= eldest.getValue().vertices;
            return true;
        }
    };
    private static final Map<Key, Boolean> SEEN = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Boolean> eldest) {
            return size() > MAX_SEEN;
        }
    };

    private static int scope = OFF;
    private static boolean recording;
    private static int vertices;
    private static int replayedWidth;

    private AvelTextMeshCache() {
    }

    public static void enterLines() {
        enter(LINES);
    }

    public static void enterComponents() {
        enter(COMPONENTS);
    }

    public static void leave() {
        scope = OFF;
    }

    public static void clear() {
        MESHES.clear();
        SEEN.clear();
        vertices = 0;
    }

    public static boolean isCachingLines() {
        return scope == LINES && !recording;
    }

    public static boolean isCachingComponents() {
        return scope == COMPONENTS && !recording;
    }

    public static int replayedWidth() {
        return replayedWidth;
    }

    public static int replayComponent(Component text, float x, float y, int color, boolean shadow, Font.DisplayMode mode, int background, Matrix4f pose, MultiBufferSource buffers, int light) {
        PROBE.set(text, true, false, x, y, color, shadow, mode.ordinal(), background);
        return replayProbe(pose, buffers, light);
    }

    public static int replayLine(FormattedCharSequence text, float x, float y, int color, boolean shadow, Font.DisplayMode mode, int background, Matrix4f pose, MultiBufferSource buffers, int light) {
        if (text == FormattedCharSequence.EMPTY) return MISS;
        PROBE.set(text, false, false, x, y, color, shadow, mode.ordinal(), background);
        return replayProbe(pose, buffers, light);
    }

    public static int replayOutline(FormattedCharSequence text, float x, float y, int color, int outlineColor, Matrix4f pose, MultiBufferSource buffers, int light) {
        if (text == FormattedCharSequence.EMPTY) return MISS;
        PROBE.set(text, false, true, x, y, color, false, 0, outlineColor);
        return replayProbe(pose, buffers, light);
    }

    public static int replayProbe(Matrix4f pose, MultiBufferSource buffers, int light) {
        Mesh mesh = MESHES.get(PROBE);
        if (mesh == null) {
            if (SEEN.remove(PROBE) != null) return RECORD;
            if (PROBE.isCacheable()) SEEN.put(PROBE.snapshot(), Boolean.TRUE);
            return MISS;
        }
        if (mesh == UNCACHEABLE) return MISS;
        emit(mesh, pose, buffers, light);
        replayedWidth = mesh.width;
        return HIT;
    }

    public static Recorder beginRecording() {
        recording = true;
        return RECORDER.reset();
    }

    public static void finishRecording(Recorder recorder) {
        recording = false;
        Mesh mesh = recorder.finish(PROBE);
        if (mesh == null) return;
        vertices += mesh.vertices;
        Mesh replaced = MESHES.put(PROBE.snapshot(), mesh);
        if (replaced != null) vertices -= replaced.vertices;
    }

    private static void enter(int kind) {
        scope = RenderSystem.isOnRenderThread() && AvelRuntimeManager.get().setting(AvelConfig.TEXT_MESH_CACHE) ? kind : OFF;
    }

    private static void emit(Mesh mesh, Matrix4f pose, MultiBufferSource buffers, int light) {
        float m00 = pose.m00();
        float m01 = pose.m01();
        float m02 = pose.m02();
        float m10 = pose.m10();
        float m11 = pose.m11();
        float m12 = pose.m12();
        float m20 = pose.m20();
        float m21 = pose.m21();
        float m22 = pose.m22();
        float m30 = pose.m30();
        float m31 = pose.m31();
        float m32 = pose.m32();
        for (Segment segment : mesh.segments) {
            VertexConsumer consumer = buffers.getBuffer(segment.type);
            float[] positions = segment.positions;
            float[] uvs = segment.uvs;
            int[] colors = segment.colors;
            for (int vertex = 0, count = segment.vertices; vertex < count; vertex++) {
                int position = vertex * 3;
                float x = positions[position];
                float y = positions[position + 1];
                float z = positions[position + 2];
                consumer.addVertex(Math.fma(m00, x, Math.fma(m10, y, Math.fma(m20, z, m30))), Math.fma(m01, x, Math.fma(m11, y, Math.fma(m21, z, m31))), Math.fma(m02, x, Math.fma(m12, y, Math.fma(m22, z, m32))))
                        .setColor(colors[vertex])
                        .setUv(uvs[vertex * 2], uvs[vertex * 2 + 1])
                        .setLight(light);
            }
        }
    }

    private static boolean isStable(Component component) {
        if (component.getStyle().isObfuscated()) return false;
        if (component.getContents() instanceof TranslatableContents translatable) {
            for (Object argument : translatable.getArgs()) {
                if (argument instanceof Component child) {
                    if (!isStable(child)) return false;
                } else if (!(argument instanceof String || argument instanceof Number)) {
                    return false;
                }
            }
        } else if (!(component.getContents() instanceof PlainTextContents)) {
            return false;
        }
        for (Component sibling : component.getSiblings()) {
            if (!isStable(sibling)) return false;
        }
        return true;
    }

    private static Component copyOf(Component component) {
        MutableComponent copy = MutableComponent.create(component.getContents()).setStyle(component.getStyle());
        for (Component sibling : component.getSiblings()) copy.append(copyOf(sibling));
        return copy;
    }

    private record Segment(RenderType type, int vertices, float[] positions, float[] uvs, int[] colors) {
    }

    private record Mesh(Segment[] segments, int width, int vertices) {
    }

    private static final class Key {
        Object text;
        boolean content;
        boolean outline;
        boolean shadow;
        int mode;
        int color;
        int background;
        float x;
        float y;

        void set(Object text, boolean content, boolean outline, float x, float y, int color, boolean shadow, int mode, int background) {
            this.text = text;
            this.content = content;
            this.outline = outline;
            this.x = x;
            this.y = y;
            this.color = color;
            this.shadow = shadow;
            this.mode = mode;
            this.background = background;
        }

        boolean isCacheable() {
            return !this.content || isStable((Component) this.text);
        }

        Key snapshot() {
            Key key = new Key();
            key.set(this.content ? copyOf((Component) this.text) : this.text, this.content, this.outline, this.x, this.y, this.color, this.shadow, this.mode, this.background);
            return key;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Key key)) return false;
            if (key.color != this.color || key.background != this.background || key.mode != this.mode || key.shadow != this.shadow || key.outline != this.outline || key.content != this.content) {
                return false;
            }
            if (Float.floatToIntBits(key.x) != Float.floatToIntBits(this.x) || Float.floatToIntBits(key.y) != Float.floatToIntBits(this.y)) {
                return false;
            }
            return this.content ? this.text.equals(key.text) : this.text == key.text;
        }

        @Override
        public int hashCode() {
            int hash = this.content ? this.text.hashCode() : System.identityHashCode(this.text);
            hash = 31 * hash + Float.floatToIntBits(this.x);
            hash = 31 * hash + Float.floatToIntBits(this.y);
            hash = 31 * hash + this.color;
            hash = 31 * hash + this.background;
            hash = 31 * hash + this.mode;
            return 31 * hash + (this.shadow ? 1 : 0) + (this.outline ? 2 : 0);
        }
    }

    public static final class Recorder implements MultiBufferSource, VertexConsumer {
        private final List<Segment> segments = new ArrayList<>();
        private RenderType type;
        private float[] positions = new float[FIRST_CAPACITY * 3];
        private float[] uvs = new float[FIRST_CAPACITY * 2];
        private int[] colors = new int[FIRST_CAPACITY];
        private int count;
        private int total;
        private boolean isInvalid;
        private boolean isComplete;
        private int width;

        Recorder reset() {
            this.segments.clear();
            this.type = null;
            this.count = 0;
            this.total = 0;
            this.isInvalid = false;
            this.isComplete = false;
            return this;
        }

        public void complete(int width) {
            this.width = width;
            this.isComplete = true;
        }

        Mesh finish(Key key) {
            flush();
            if (!this.isComplete) return null;
            if (this.isInvalid || !key.content && hasObfuscation((FormattedCharSequence) key.text)) return UNCACHEABLE;
            return new Mesh(this.segments.toArray(new Segment[0]), this.width, this.total);
        }

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            if (renderType != this.type) {
                flush();
                this.type = renderType;
                if (renderType.format() != DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP || renderType.mode() != VertexFormat.Mode.QUADS) {
                    this.isInvalid = true;
                }
            }
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (this.count == this.colors.length) grow();
            int position = this.count * 3;
            this.positions[position] = x;
            this.positions[position + 1] = y;
            this.positions[position + 2] = z;
            this.colors[this.count] = -1;
            this.uvs[this.count * 2] = 0.0f;
            this.uvs[this.count * 2 + 1] = 0.0f;
            this.count++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            this.colors[this.count - 1] = (alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | blue & 0xFF;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.uvs[(this.count - 1) * 2] = u;
            this.uvs[(this.count - 1) * 2 + 1] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            this.isInvalid = true;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.isInvalid = true;
            return this;
        }

        private void flush() {
            if (this.count == 0) return;
            this.segments.add(new Segment(this.type, this.count, Arrays.copyOf(this.positions, this.count * 3), Arrays.copyOf(this.uvs, this.count * 2), Arrays.copyOf(this.colors, this.count)));
            this.total += this.count;
            this.count = 0;
        }

        private void grow() {
            int capacity = this.colors.length * 2;
            this.positions = Arrays.copyOf(this.positions, capacity * 3);
            this.uvs = Arrays.copyOf(this.uvs, capacity * 2);
            this.colors = Arrays.copyOf(this.colors, capacity);
        }

        private static boolean hasObfuscation(FormattedCharSequence text) {
            return !text.accept((position, style, codePoint) -> !style.isObfuscated());
        }
    }
}
