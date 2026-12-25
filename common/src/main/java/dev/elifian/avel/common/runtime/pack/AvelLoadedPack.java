package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackKey;
import dev.elifian.avel.common.pack.compat.AvelCompatSections;
import dev.elifian.avel.common.pack.compat.AvelElementVariantPacks;
import dev.elifian.avel.common.pack.compat.AvelInferredCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompatMapping;
import dev.elifian.avel.common.pack.compat.AvelPackFile;
import dev.elifian.avel.common.pack.compat.AvelPatchedPackSource;
import dev.elifian.avel.common.pack.compat.AvelSourcePatch;
import dev.elifian.avel.common.pack.convert.AvelPackConverter;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.load.reuse.AvelPackLoadReuse;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.runtime.texture.AvelPackTextures;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

record AvelLoadedPack(String name, AvelPack pack, AvelElementVariantPacks elementVariants, AvelGbufferLayout gbuffer, boolean appliesSkyColor, AvelPackTextures textures, List<String> problems, Map<String, String> forcedOptions, Map<String, String> forcedOriginals, @Nullable AvelNativeSources nativeSources) {

    static AvelLoadedPack none() {
        return new AvelLoadedPack(null, null, null, AvelGbufferLayout.defaults(), false, AvelPackTextures.NONE, List.of(), null, Map.of(), null);
    }

    static AvelLoadedPack failed(String name, Exception exception) {
        Avel.LOGGER.error("Cannot load shader pack {}", name, exception);
        String message = exception.getMessage() == null ? Component.translatable("avel.packs.load_crashed").getString() : exception.getMessage();
        return failed(name, message);
    }

    /** A conversion an older Avel made fails on this one's checks; the player needs the way out, not the check that failed. */
    private static AvelLoadedPack outdated(String name, Exception exception) {
        Avel.LOGGER.error("Cannot load shader pack {}, converted by an older Avel", name, exception);
        return failed(name, Component.translatable("avel.packs.outdated_conversion").getString());
    }

    private static AvelLoadedPack failed(String name, String message) {
        return new AvelLoadedPack(name, null, null, AvelGbufferLayout.defaults(), false, AvelPackTextures.NONE, List.of(message.split("\n")), null, Map.of(), null);
    }

    static AvelLoadedPack load(AvelOptionStore.SavedSettings stored, Callable<AvelPackSource> openPack, Path packPath, String name, Map<String, String> macros, Set<AvelPackFeature> supportedFeatures, List<AvelPackCompatMapping> explicitMappings, boolean isUpscaling) {
        AvelPackSource source = null;
        try {
            source = openPack.call();
            AvelPackFile packFile = packPath == null ? AvelPackFile.builtIn(name) : AvelPackFile.of(packPath);
            AvelPackLoadReuse reuse = AvelPackLoadReuse.create();
            AvelPack loaded = AvelPackLoader.load(source, Map.of(), stored.values(), stored.profile(), macros, supportedFeatures, reuse);
            List<AvelPackCompatMapping> packMappings = new ArrayList<>(explicitMappings);
            List<AvelSourcePatch> patches = AvelPackCompat.patches(packFile, loaded, packMappings);
            if (!patches.isEmpty()) {
                source = new AvelPatchedPackSource(source, patches);
                loaded = AvelPackLoader.load(source, Map.of(), stored.values(), stored.profile(), macros, supportedFeatures, reuse);
            }
            if (loaded.isNative()) {
                List<String> notices = packPath != null && AvelPackConverter.isOutdated(packPath) ? List.of(Component.translatable("avel.packs.outdated_conversion.loaded").getString()) : List.of();
                return new AvelLoadedPack(name, loaded, null, loaded.contents().gbuffer(), false, AvelPackTextures.read(loaded, source), notices, null, Map.of(), AvelNativeSources.read(source));
            }
            List<AvelPackCompatMapping> mappings = new ArrayList<>();
            mappings.add(AvelInferredCompat.mapping(AvelPackKey.of(name), loaded, source));
            mappings.addAll(packMappings);
            AvelPackSource openSource = source;
            Map<String, String> defaults = AvelPackCompat.section(packFile, loaded, mappings, AvelCompatSections.DEFAULTS);
            Map<String, String> optionDefaults = defaults == null ? Map.of() : defaults;
            Map<String, String> temporalOptions = isUpscaling ? AvelPackCompat.section(packFile, loaded, mappings, AvelCompatSections.TEMPORAL_UPSCALE) : null;
            boolean hasTemporalOptions = temporalOptions != null && !temporalOptions.isEmpty();
            Map<String, String> values = hasTemporalOptions ? withOverrides(stored.values(), temporalOptions) : stored.values();
            if (hasTemporalOptions || !optionDefaults.isEmpty()) {
                loaded = AvelPackLoader.load(source, optionDefaults, values, stored.profile(), macros, supportedFeatures, reuse);
            }
            Map<String, String> baseValues = values;
            AvelPackLoadReuse variantReuse = reuse.readOnly();
            AvelElementVariantPacks elementVariants = AvelPackCompat.elementVariants(packFile, loaded, mappings, overrides -> AvelPackLoader.load(openSource, optionDefaults, withOverrides(baseValues, overrides), stored.profile(), macros, supportedFeatures, variantReuse), Util.backgroundExecutor());
            AvelGbufferLayout gbuffer = AvelPackCompat.section(packFile, loaded, mappings, AvelCompatSections.GBUFFER);
            if (gbuffer == null) gbuffer = AvelGbufferLayout.defaults();
            boolean appliesSkyColor = Boolean.TRUE.equals(AvelPackCompat.section(packFile, loaded, mappings, AvelCompatSections.APPLIES_SKY_COLOR));
            Map<String, String> originals = new HashMap<>();
            if (temporalOptions != null) {
                for (String option : temporalOptions.keySet()) {
                    String original = stored.values().get(option);
                    if (original != null) originals.put(option, original);
                }
            }
            return new AvelLoadedPack(name, loaded, elementVariants, gbuffer, appliesSkyColor, AvelPackTextures.read(loaded, source), List.of(), temporalOptions, originals, null);
        } catch (Exception exception) {
            return packPath != null && AvelPackConverter.isOutdated(packPath) ? outdated(name, exception) : failed(name, exception);
        } finally {
            if (source != null) source.close();
        }
    }

    private static Map<String, String> withOverrides(Map<String, String> userValues, Map<String, String> overrides) {
        Map<String, String> values = new HashMap<>(userValues);
        values.putAll(overrides);
        return values;
    }

    boolean temporalUpscale() {
        return this.forcedOptions != null || isNative();
    }

    boolean isNative() {
        return this.pack != null && this.pack.isNative();
    }
}
