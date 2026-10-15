package dev.elifian.chaoslumen.common.api.decal;

import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A texture projected onto the terrain inside an oriented box: blood, scorch marks, footprints, graffiti, puddles of
 * oil. The picture is a block atlas sprite or any texture file (LumenDecalTexture). Decals are drawn through
 * LumenShaderHook.SURFACE, so every pack lights, fogs and shadows them like the terrain they lie on.
 *
 * @param center         box centre in absolute level coordinates
 * @param normal         unit direction the decal faces (out of the surface it covers)
 * @param up             unit direction of the texture's top edge, perpendicular to normal
 * @param width          box size along the texture's horizontal axis, in blocks
 * @param height         box size along up, in blocks
 * @param depth          box size along normal, in blocks; surfaces outside it are not covered
 * @param texture        block atlas sprite or texture file the decal shows
 * @param argb           tint multiplied with the sprite; alpha is the opacity
 * @param emission       emissive strength 0..1 written where the decal covers the surface
 * @param durationMillis time until the decal starts fading out, -1 for permanent decals
 * @param fadeOutMillis  fade-out time after the duration or after removal
 */
@ChaosApi.Since("0.1.0")
public record LumenDecal(Vec3 center, Vector3fc normal, Vector3fc up, float width, float height, float depth,
        LumenDecalTexture texture, int argb, float emission, long durationMillis, long fadeOutMillis) {
    /** Duration of decals that stay until removed. */
    public static final long PERMANENT = -1L;

    private static final float DEFAULT_DEPTH = 0.25f;
    private static final int OPAQUE_WHITE = 0xFFFFFFFF;
    private static final long DEFAULT_FADE_OUT_MILLIS = 500L;
    private static final float MIN_LENGTH_SQUARED = 1.0e-6f;
    private static final float MOSTLY_VERTICAL = 0.9f;
    private static final Vector3fc WORLD_UP = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final Vector3fc NORTH = new Vector3f(0.0f, 0.0f, -1.0f);

    public LumenDecal {
        Objects.requireNonNull(center, "center");
        Objects.requireNonNull(texture, "texture");
        if (normal.lengthSquared() < MIN_LENGTH_SQUARED) {
            throw new IllegalArgumentException("Decal normal must not be zero");
        }
        normal = new Vector3f(normal).normalize();
        up = perpendicularUp(normal, up);
        if (!(width > 0.0f) || !(height > 0.0f) || !(depth > 0.0f)) {
            throw new IllegalArgumentException("Decal size must be positive");
        }
    }

    /** Starts a decal showing a block atlas sprite. */
    public static Builder builder(ResourceLocation sprite) {
        return new Builder(LumenDecalTexture.sprite(sprite));
    }

    /** Starts a decal showing texture. */
    public static Builder builder(LumenDecalTexture texture) {
        return new Builder(Objects.requireNonNull(texture, "texture"));
    }

    /** Unit direction of the texture's right edge: up x normal. */
    public Vector3f right() {
        return new Vector3f(this.up).cross(this.normal);
    }

    private static Vector3fc perpendicularUp(Vector3fc normal, Vector3fc requestedUp) {
        Vector3f projected = projectOntoPlane(requestedUp, normal);
        if (projected.lengthSquared() < MIN_LENGTH_SQUARED) {
            projected = projectOntoPlane(fallbackUp(normal), normal);
        }
        return projected.normalize();
    }

    private static Vector3f projectOntoPlane(Vector3fc vector, Vector3fc planeNormal) {
        return new Vector3f(vector).fma(-vector.dot(planeNormal), planeNormal);
    }

    private static Vector3fc fallbackUp(Vector3fc normal) {
        boolean isMostlyVertical = Math.abs(normal.y()) >= MOSTLY_VERTICAL;
        return isMostlyVertical ? NORTH : WORLD_UP;
    }

    /** Collects the placement and look of a decal. */
    public static final class Builder {
        private final LumenDecalTexture texture;
        private Vec3 center = Vec3.ZERO;
        private Vector3fc normal = new Vector3f(0.0f, 1.0f, 0.0f);
        private Vector3fc up = new Vector3f(0.0f, 0.0f, -1.0f);
        private float width = 1.0f;
        private float height = 1.0f;
        private float depth = DEFAULT_DEPTH;
        private int argb = OPAQUE_WHITE;
        private float emission;
        private long durationMillis = PERMANENT;
        private long fadeOutMillis = DEFAULT_FADE_OUT_MILLIS;

        private Builder(LumenDecalTexture texture) {
            this.texture = texture;
        }

        /** Centre of the decal box in absolute level coordinates. */
        public Builder at(Vec3 center) {
            this.center = Objects.requireNonNull(center, "center");
            return this;
        }

        /** Faces face (the decal lies on surfaces looking that way), texture top towards up. */
        public Builder facing(Direction face, Direction up) {
            return oriented(face.step(), up.step());
        }

        /** Faces normal, texture top towards up (projected perpendicular to normal). */
        public Builder oriented(Vector3fc normal, Vector3fc up) {
            this.normal = new Vector3f(Objects.requireNonNull(normal, "normal"));
            this.up = new Vector3f(Objects.requireNonNull(up, "up"));
            return this;
        }

        /** Texture size in blocks. */
        public Builder size(float width, float height) {
            this.width = width;
            this.height = height;
            return this;
        }

        /** Thickness of the box along the normal in blocks; 0.25 by default. */
        public Builder depth(float depth) {
            this.depth = depth;
            return this;
        }

        /** Tint 0xAARRGGBB; alpha is the opacity. */
        public Builder tint(int argb) {
            this.argb = argb;
            return this;
        }

        /** Emissive strength 0..1. */
        public Builder emission(float emission) {
            this.emission = emission;
            return this;
        }

        /** Removes the decal by itself after durationMillis (plus the fade-out). */
        public Builder lasting(long durationMillis) {
            this.durationMillis = durationMillis;
            return this;
        }

        /** Fade-out time; 500 ms by default. */
        public Builder fadingOut(long fadeOutMillis) {
            this.fadeOutMillis = Math.max(0L, fadeOutMillis);
            return this;
        }

        public LumenDecal build() {
            return new LumenDecal(this.center, this.normal, this.up, this.width, this.height, this.depth, this.texture,
                    this.argb, this.emission, this.durationMillis, this.fadeOutMillis);
        }
    }
}
