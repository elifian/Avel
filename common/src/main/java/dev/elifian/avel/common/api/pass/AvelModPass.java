package dev.elifian.avel.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * Mod-owned fullscreen, screen, compute, or callback pass. Shader passes use pack targets and uniforms; compilation
 * failures are reported and skipped.
 */
@ChaosApi.Since("0.1.0")
public final class AvelModPass {
    /** How the pass runs. */
    public enum Kind {
        /** A fragment shader drawn over the whole screen into colour targets. */
        FULLSCREEN,
        /** A fragment shader that reads the screen image as avel_screen and replaces it. */
        SCREEN,
        /** A compute shader dispatch. */
        COMPUTE,
        /** Java code run through an AvelPassCallback. */
        CALLBACK
    }

    /** Number of colortex targets a fullscreen pass can write. */
    public static final int COLOR_TARGET_COUNT = 16;

    /**
     * Fullscreen vertex stage used when a fullscreen pass gives none: passes varying vec2 texcoord like pack
     * composite programs.
     */
    public static final String DEFAULT_VERTEX = AvelShaderResources.load("runtime/default_fullscreen.vsh");

    private final String id;
    private final Kind kind;
    private final String vertexSource;
    private final String source;
    private final int[] drawBuffers;
    private final int[] workGroups;
    private final int[] localSize;
    private final AvelPassCallback callback;
    private final List<AvelModTarget> targets;

    private AvelModPass(String id, Kind kind, String vertexSource, String source, int[] drawBuffers,
            int[] workGroups, int[] localSize, AvelPassCallback callback, List<AvelModTarget> targets) {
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
        this.targets = targets;
    }

    /**
     * Fullscreen fragment pass.
     *
     * @param id          unique pass id, e.g. "mymod:blood_tint"; also the pass name in events and diagnostics
     * @param fragment    fragment stage source
     * @param drawBuffers colortex index written by output location i, at least one
     */
    public static AvelModPass fullscreen(String id, String fragment, int... drawBuffers) {
        Objects.requireNonNull(fragment, "fragment");
        if (drawBuffers.length == 0 || drawBuffers.length > COLOR_TARGET_COUNT) {
            throw new IllegalArgumentException("A fullscreen pass writes 1.." + COLOR_TARGET_COUNT + " draw buffers");
        }
        for (int buffer : drawBuffers) {
            if (buffer < 0 || buffer >= COLOR_TARGET_COUNT) {
                throw new IllegalArgumentException("colortex index out of range: " + buffer);
            }
        }
        return new AvelModPass(id, Kind.FULLSCREEN, DEFAULT_VERTEX, fragment, drawBuffers.clone(), null, null, null,
                List.of());
    }

    /**
     * Fullscreen fragment pass that writes the mod's own targets instead of the pack's: output location i goes to
     * targets[i], drawn at the first target's size. All targets must have the same scale.
     *
     * @param id       unique pass id
     * @param fragment fragment stage source
     */
    public static AvelModPass intoTargets(String id, String fragment, AvelModTarget first, AvelModTarget... rest) {
        Objects.requireNonNull(fragment, "fragment");
        List<AvelModTarget> targets = new ArrayList<>(rest.length + 1);
        targets.add(Objects.requireNonNull(first, "first"));
        for (AvelModTarget target : rest) {
            if (target.scale() != first.scale()) {
                throw new IllegalArgumentException("Targets of one pass must have the same scale");
            }
            targets.add(target);
        }
        if (targets.size() > COLOR_TARGET_COUNT) {
            throw new IllegalArgumentException("A pass writes at most " + COLOR_TARGET_COUNT + " targets");
        }
        return new AvelModPass(id, Kind.FULLSCREEN, DEFAULT_VERTEX, fragment, null, null, null, null,
                List.copyOf(targets));
    }

    /**
     * Screen pass written like a pack final program. avel_screen is a clamped, linearly filtered copy taken
     * immediately before the pass. Output location zero replaces the screen without blending.
     *
     * At the end of the FINAL stage the pass sees the completed frame. Earlier screen passes may be overwritten by
     * the pack's final program. Multiple screen passes at one point form a chain, each reading the previous result.
     *
     * @param id unique pass id, also used by events and diagnostics
     * @param fragment fragment shader source
     */
    public static AvelModPass screen(String id, String fragment) {
        return new AvelModPass(id, Kind.SCREEN, DEFAULT_VERTEX, Objects.requireNonNull(fragment, "fragment"), null,
                null, null, null, List.of());
    }

    /**
     * Creates a screen pass from assets/<namespace>/<path> on the classpath.
     *
     * @throws IllegalStateException when the resource does not exist
     */
    public static AvelModPass screen(String id, ResourceLocation fragmentFile) {
        return screen(id, AvelShaderResources.load(Objects.requireNonNull(fragmentFile, "fragmentFile")));
    }

    /** Same fullscreen or screen pass with its own vertex stage. */
    public AvelModPass withVertex(String vertexSource) {
        if (this.kind != Kind.FULLSCREEN && this.kind != Kind.SCREEN) {
            throw new IllegalStateException("Only fullscreen and screen passes have a vertex stage");
        }
        return new AvelModPass(this.id, this.kind, Objects.requireNonNull(vertexSource, "vertexSource"), this.source,
                this.drawBuffers, null, null, null, this.targets);
    }

    /** Compute pass dispatched with a fixed number of work groups. */
    public static AvelModPass compute(String id, String source, int groupsX, int groupsY, int groupsZ) {
        if (groupsX < 1 || groupsY < 1 || groupsZ < 1) {
            throw new IllegalArgumentException("Work group counts must be positive");
        }
        return new AvelModPass(id, Kind.COMPUTE, null, Objects.requireNonNull(source, "source"), null,
                new int[] {groupsX, groupsY, groupsZ}, null, null, List.of());
    }

    /**
     * Compute pass with one invocation per internal-resolution pixel. localX and localY must match the shader's local
     * work-group size.
     */
    public static AvelModPass computePerPixel(String id, String source, int localX, int localY) {
        if (localX < 1 || localY < 1) {
            throw new IllegalArgumentException("Local sizes must be positive");
        }
        return new AvelModPass(id, Kind.COMPUTE, null, Objects.requireNonNull(source, "source"), null, null,
                new int[] {localX, localY}, null, List.of());
    }

    /** Pass that runs callback with the pack's render targets. */
    public static AvelModPass callback(String id, AvelPassCallback callback) {
        return new AvelModPass(id, Kind.CALLBACK, null, null, null, null, null,
                Objects.requireNonNull(callback, "callback"), List.of());
    }

    /** Unique pass id, also the pass name in events and diagnostics. */
    public String id() {
        return this.id;
    }

    public Kind kind() {
        return this.kind;
    }

    /** Vertex source of a fullscreen or screen pass, null otherwise. */
    public String vertexSource() {
        return this.vertexSource;
    }

    /** Fragment (fullscreen, screen) or compute source, null for callbacks. */
    public String source() {
        return this.source;
    }

    /** Mod targets a fullscreen pass writes, empty when it writes the pack's colortex targets. */
    public List<AvelModTarget> targets() {
        return this.targets;
    }

    /** Copy of the draw buffers of a fullscreen pass, null otherwise. */
    public int[] drawBuffers() {
        return this.drawBuffers == null ? null : this.drawBuffers.clone();
    }

    /** Copy of the fixed work group counts of a compute pass, null when per-pixel or not compute. */
    public int[] workGroups() {
        return this.workGroups == null ? null : this.workGroups.clone();
    }

    /** Copy of the local size of a per-pixel compute pass, null otherwise. */
    public int[] localSize() {
        return this.localSize == null ? null : this.localSize.clone();
    }

    /** Java code of a callback pass, null otherwise. */
    public AvelPassCallback callback() {
        return this.callback;
    }
}
