package dev.elifian.chaoslumen.common.api.decal;

import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.resources.ResourceLocation;

/** Where a decal takes its picture from. */
@ChaosApi.Since("0.1.0")
public sealed interface LumenDecalTexture permits LumenDecalTexture.Sprite, LumenDecalTexture.Image {
    /** A sprite of the block atlas, e.g. minecraft:block/redstone_block. */
    static Sprite sprite(ResourceLocation sprite) {
        return new Sprite(sprite);
    }

    /** A whole texture file, e.g. mymod:textures/decal/blood.png. */
    static Image image(ResourceLocation texture) {
        return new Image(texture, 0.0f, 0.0f, 1.0f, 1.0f);
    }

    /**
     * Part of a texture file in 0..1 coordinates of that file, origin top left: one frame of a sprite sheet or one
     * variant of a texture with several.
     */
    static Image image(ResourceLocation texture, float minU, float minV, float maxU, float maxV) {
        return new Image(texture, minU, minV, maxU, maxV);
    }

    record Sprite(ResourceLocation sprite) implements LumenDecalTexture {
        public Sprite {
            Objects.requireNonNull(sprite, "sprite");
        }
    }

    /**
     * A texture file loaded into ChaosLumen's decal texture (up to 2048x2048 for all images together), so it does not
     * have to be in any atlas. The first decal using a file loads it; resource reloads load it again.
     */
    record Image(ResourceLocation texture, float minU, float minV, float maxU, float maxV)
            implements LumenDecalTexture {
        public Image {
            Objects.requireNonNull(texture, "texture");
            if (!(minU >= 0.0f && minU < maxU && maxU <= 1.0f && minV >= 0.0f && minV < maxV && maxV <= 1.0f)) {
                throw new IllegalArgumentException("Image region must be a non-empty part of 0..1");
            }
        }
    }
}
