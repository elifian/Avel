package dev.elifian.avel.common.runtime.texture;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.runtime.texture.target.AvelTargetSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Which pack texture each sampler of a classic pack reads, decided without a GPU. Textures come from the
 * {@code texture.<stage>.<sampler>} and {@code customTexture.<sampler>} keys of shaders.properties that load; a sampler
 * finds one by stage, by name or its color buffer alias, and by dimensions for raw textures.
 */
public final class AvelCustomTextureSlots {
    public static final int UNTYPED = 0;
    private static final int DEFAULT_DIMENSIONS = 2;
    private static final String TEXTURE_KEY_PREFIX = "texture.";
    private static final String CUSTOM_TEXTURE_KEY_PREFIX = "customTexture.";
    private static final String COLOR_TEXTURE_PREFIX = "colortex";
    private static final String EVERY_STAGE = "";
    private static final String DYNAMIC_TEXTURE_PREFIX = "dynamic/";

    private final List<Entry> entries = new ArrayList<>();
    private final Map<SamplerSlot, String> keysBySlot = new HashMap<>();

    public AvelCustomTextureSlots(AvelPack pack, AvelPackTextures files, Consumer<String> problems) {
        for (String problem : files.problems()) problems.accept(problem);
        for (Map.Entry<String, String> declared : pack.properties().textures().entrySet()) {
            String key = declared.getKey();
            String path = declared.getValue().trim().split("\\s+")[0];
            if (path.contains(":")) {
                ResourceLocation location = ResourceLocation.tryParse(path);
                if (location == null || location.getPath().startsWith(DYNAMIC_TEXTURE_PREFIX)) {
                    problems.accept(key + ": unsupported resource texture " + path);
                    continue;
                }
                this.add(new GameTexture(key, location), UNTYPED);
            } else {
                AvelPackTextures.Decoded decoded = files.texture(key);
                if (decoded != null) this.add(new FileTexture(key, decoded), decoded.raw() == null ? UNTYPED : decoded.raw().dimensions());
            }
        }
    }

    /** Textures that load, in declaration order. */
    public List<Entry> entries() {
        return this.entries;
    }

    /** Key of the raw texture a sampler of these dimensions reads in a stage, or null. */
    public @Nullable String typedKey(String stage, String sampler, int dimensions) {
        String key = this.keysBySlot.get(new SamplerSlot(stage, sampler, dimensions));
        return key != null ? key : this.keysBySlot.get(new SamplerSlot(EVERY_STAGE, sampler, dimensions));
    }

    /** Key of the image texture a sampler reads in a stage, or null. */
    public @Nullable String untypedKey(String stage, String sampler) {
        String key = this.stageUntypedKey(stage, sampler);
        return key != null ? key : this.stageUntypedKey(EVERY_STAGE, sampler);
    }

    private @Nullable String stageUntypedKey(String stage, String sampler) {
        String key = this.keysBySlot.get(new SamplerSlot(stage, sampler, UNTYPED));
        if (key != null) return key;
        String alias = colorBufferAlias(sampler);
        return alias == null ? null : this.keysBySlot.get(new SamplerSlot(stage, alias, UNTYPED));
    }

    private void add(Entry entry, int dimensions) {
        this.entries.add(entry);
        String key = entry.key();
        if (key.startsWith(CUSTOM_TEXTURE_KEY_PREFIX)) {
            this.keysBySlot.put(new SamplerSlot(EVERY_STAGE, key.substring(CUSTOM_TEXTURE_KEY_PREFIX.length()), dimensions), key);
            return;
        }
        String[] stageAndSampler = key.substring(TEXTURE_KEY_PREFIX.length()).split("\\.");
        if (stageAndSampler.length > 1) this.keysBySlot.put(new SamplerSlot(stageAndSampler[0], stageAndSampler[1], dimensions), key);
    }

    private static @Nullable String colorBufferAlias(String sampler) {
        int legacyIndex = AvelTargetSettings.legacyColorBufferIndex(sampler);
        if (legacyIndex >= 0) return COLOR_TEXTURE_PREFIX + legacyIndex;
        if (!sampler.startsWith(COLOR_TEXTURE_PREFIX)) return null;
        int index = AvelTargetSettings.parseBufferIndex(sampler.substring(COLOR_TEXTURE_PREFIX.length()));
        return index >= 0 ? AvelTargetSettings.legacyColorBufferName(index) : null;
    }

    public sealed interface Entry {
        String key();

        /** Name programs sample the texture by: the declaration of a native pack, the sampler of a classic one. */
        default String sampler() {
            return this.key().substring(this.key().lastIndexOf('.') + 1);
        }
    }

    /** A game texture, looked up again at each bind because resource reloads replace it. */
    public record GameTexture(String key, ResourceLocation location) implements Entry {
    }

    /** A texture file of the pack, decoded once. */
    public record FileTexture(String key, AvelPackTextures.Decoded decoded) implements Entry {
        int dimensions() {
            return this.decoded.raw() == null ? DEFAULT_DIMENSIONS : this.decoded.raw().dimensions();
        }
    }

    private record SamplerSlot(String stage, String sampler, int dimensions) {
    }
}
