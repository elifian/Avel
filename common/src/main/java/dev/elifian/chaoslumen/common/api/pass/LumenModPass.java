package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * Mod-owned fullscreen, screen, compute, or callback pass. Shader passes use pack targets and uniforms; compilation
 * failures are reported and skipped.
 */
public final class LumenModPass {
    /** How the pass runs. */
    public enum Kind {
        /** A fragment shader drawn over the whole screen into colour targets. */
        FULLSCREEN,
        /** A fragment shader that reads the screen image as lumen_screen and replaces it. */
        SCREEN,
        /** A compute shader dispatch. */
        COMPUTE,
        /** Java code run through a LumenPassCallback. */
        CALLBACK
    }

    /** Number of colortex targets a fullscreen pass can write. */
    public static final int COLOR_TARGET_COUNT = 16;

    /**
     * Fullscreen vertex stage used when a fullscreen pass gives none: passes varying vec2 texcoord like pack
     * composite programs.
     */
    public static final String DEFAULT_VERTEX = LumenShaderResources.load("runtime/default_fullscreen.vsh");

    private final String id;
    private final Kind kind;
    private final String vertexSource;
    private final String source;
    private final int[] drawBuffers;
    private final int[] workGroups;
    private final int[] localSize;
    private final LumenPassCallback callback;

    private LumenModPass(String id, Kind kind, String vertexSource, String source, int[] drawBuffers,
            int[] workGroups, int[] localSize, LumenPassCallback callback) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Mod pass id must not be empty");
        }
        this.id = id;
        this.kind = kind;
        this.vertexSource = vertexSource;
        this.source = source;
        this.drawBuffers = drawBuffers;
        this.workGroups = workGroups;
        this.localSize = localSize;
        this.callback = callback;
    }

    /**
     * Fullscreen fragment pass.
     *
     * @param id          unique pass id, e.g. {@code "mymod:blood_tint"}; also the pass name in events and diagnostics
     * @param fragment    fragment stage source
     * @param drawBuffers colortex index written by output location {@code i}, at least one
     */
    public static LumenModPass fullscreen(String id, String fragment, int... drawBuffers) {
        Objects.requireNonNull(fragment, "fragment");
        if (drawBuffers.length == 0 || drawBuffers.length > COLOR_TARGET_COUNT) {
            throw new IllegalArgumentException("A fullscreen pass writes 1.." + COLOR_TARGET_COUNT + " draw buffers");
        }
        for (int buffer : drawBuffers) {
            if (buffer < 0 || buffer >= COLOR_TARGET_COUNT) {
                throw new IllegalArgumentException("colortex index out of range: " + buffer);
            }
        }
        return new LumenModPass(id, Kind.FULLSCREEN, DEFAULT_VERTEX, fragment, drawBuffers.clone(), null, null, null);
    }

    /**
     * Screen pass, written like a pack {@code final} program. {@code uniform sampler2D lumen_screen} is a copy of the
     * screen taken right before the pass runs (screen resolution, linear filtered, clamped to the edge); output
     * location {@code 0} ({@code gl_FragData[0]} / {@code layout(location = 0) out}) replaces the screen colour
     * without blending. Every other sampler and uniform of a fullscreen pass is available too, and the default vertex
     * stage passes {@code varying vec2 texcoord}.
     *
     * <p>At {@link LumenPassPoint#stageEnd LumenPassPoint.stageEnd(LumenStage.FINAL)} or after {@code final} the
     * pass sees the finished frame. At earlier points it draws onto the screen as it is then, which the pack's
     * {@code final} program later overwrites. Several screen passes at one point chain: each reads the output of the
     * previous one.</p>
     *
     * @param id       unique pass id, e.g. {@code "mymod:heat_haze"}; also the pass name in events and diagnostics
     * @param fragment fragment stage source
     */
    public static LumenModPass screen(String id, String fragment) {
        return new LumenModPass(id, Kind.SCREEN, DEFAULT_VERTEX, Objects.requireNonNull(fragment, "fragment"), null,
                null, null, null);
    }

    /**
     * {@link #screen(String, String) Screen pass} whose fragment stage is read from the classpath at
     * {@code assets/<namespace>/<path>} of {@code fragmentFile}.
     *
     * @throws IllegalStateException when the file does not exist
     */
    public static LumenModPass screen(String id, ResourceLocation fragmentFile) {
        return screen(id, LumenShaderResources.load(Objects.requireNonNull(fragmentFile, "fragmentFile")));
    }

    /** Same fullscreen or screen pass with its own vertex stage. */
    public LumenModPass withVertex(String vertexSource) {
        if (this.kind != Kind.FULLSCREEN && this.kind != Kind.SCREEN) {
            throw new IllegalStateException("Only fullscreen and screen passes have a vertex stage");
        }
        return new LumenModPass(this.id, this.kind, Objects.requireNonNull(vertexSource, "vertexSource"), this.source,
                this.drawBuffers, null, null, null);
    }

    /** Compute pass dispatched with a fixed number of work groups. */
    public static LumenModPass compute(String id, String source, int groupsX, int groupsY, int groupsZ) {
        if (groupsX < 1 || groupsY < 1 || groupsZ < 1) {
            throw new IllegalArgumentException("Work group counts must be positive");
        }
        return new LumenModPass(id, Kind.COMPUTE, null, Objects.requireNonNull(source, "source"), null,
                new int[] {groupsX, groupsY, groupsZ}, null, null);
    }

    /**
     * Compute pass with one invocation per screen pixel (at the internal render resolution): dispatches
     * {@code ceil(width / localX) x ceil(height / localY)} groups; {@code localX}/{@code localY} must match the
     * shader's {@code layout(local_size_x, local_size_y)}.
     */
    public static LumenModPass computePerPixel(String id, String source, int localX, int localY) {
        if (localX < 1 || localY < 1) {
            throw new IllegalArgumentException("Local sizes must be positive");
        }
        return new LumenModPass(id, Kind.COMPUTE, null, Objects.requireNonNull(source, "source"), null, null,
                new int[] {localX, localY}, null);
    }

    /** Pass that runs {@code callback} with the pack's render targets. */
    public static LumenModPass callback(String id, LumenPassCallback callback) {
        return new LumenModPass(id, Kind.CALLBACK, null, null, null, null, null,
                Objects.requireNonNull(callback, "callback"));
    }

    /** Unique pass id, also the pass name in events and diagnostics. */
    public String id() {
        return this.id;
    }

    /** How the pass runs. */
    public Kind kind() {
        return this.kind;
    }

    /** Vertex source of a fullscreen or screen pass, {@code null} otherwise. */
    public String vertexSource() {
        return this.vertexSource;
    }

    /** Fragment (fullscreen, screen) or compute source, {@code null} for callbacks. */
    public String source() {
        return this.source;
    }

    /** Copy of the draw buffers of a fullscreen pass, {@code null} otherwise. */
    public int[] drawBuffers() {
        return this.drawBuffers == null ? null : this.drawBuffers.clone();
    }

    /** Copy of the fixed work group counts of a compute pass, {@code null} when per-pixel or not compute. */
    public int[] workGroups() {
        return this.workGroups == null ? null : this.workGroups.clone();
    }

    /** Copy of the local size of a per-pixel compute pass, {@code null} otherwise. */
    public int[] localSize() {
        return this.localSize == null ? null : this.localSize.clone();
    }

    /** Java code of a callback pass, {@code null} otherwise. */
    public LumenPassCallback callback() {
        return this.callback;
    }
}
