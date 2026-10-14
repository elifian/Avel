package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A screen-sized texture owned by a mod, for effects that need their own buffers: blur and bloom chains at a lower
 * resolution, masks, feedback that reads its own previous frame. Passes made with LumenModPass.intoTargets write it;
 * every mod pass and pack program can read it as uniform sampler2D <name>. Its size follows the pack's internal
 * resolution times scale, it keeps its content between frames and starts black after every resize or reload.
 *
 * @param name   GLSL sampler name, unique across mods, e.g. mymod_blurHalf
 * @param format texel format
 * @param scale  size relative to the internal resolution, (0, 1]
 * @param linear whether sampling filters linearly (true) or picks the nearest texel
 */
@ChaosApi.Since("0.1.0")
public record LumenModTarget(String name, Format format, float scale, boolean linear) {
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    public enum Format {
        RGBA8,
        RGBA16F,
        RGBA32F,
        R16F,
        R32F,
        RG16F
    }

    public LumenModTarget {
        Objects.requireNonNull(format, "format");
        if (name == null || !NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Target name must be a GLSL identifier: " + name);
        }
        if (!(scale > 0.0f && scale <= 1.0f)) {
            throw new IllegalArgumentException("Target scale must be in (0, 1], was " + scale);
        }
    }

    /** Full-resolution, linearly filtered target. */
    public static LumenModTarget of(String name, Format format) {
        return new LumenModTarget(name, format, 1.0f, true);
    }

    /** Copy at scale of the internal resolution. */
    public LumenModTarget scaled(float scale) {
        return new LumenModTarget(this.name, this.format, scale, this.linear);
    }

    /** Copy sampled with nearest filtering. */
    public LumenModTarget nearest() {
        return new LumenModTarget(this.name, this.format, this.scale, false);
    }
}
