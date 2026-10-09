package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackKey;
import dev.elifian.chaoslumen.common.pack.compat.LumenCompatSections;
import dev.elifian.chaoslumen.common.pack.compat.LumenElementVariantPacks;
import dev.elifian.chaoslumen.common.pack.compat.LumenInferredCompat;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompat;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompatMapping;
import dev.elifian.chaoslumen.common.pack.compat.LumenPatchedPackSource;
import dev.elifian.chaoslumen.common.pack.compat.LumenSourcePatch;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoader;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionStore;
import dev.elifian.chaoslumen.common.pack.properties.LumenIrisFeature;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import dev.elifian.chaoslumen.common.runtime.texture.LumenPackTextures;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;

record LumenLoadedPack(String name, LumenPack pack, LumenElementVariantPacks elementVariants,
        LumenGbufferLayout gbuffer, boolean appliesSkyColor, LumenPackSource source, LumenPackTextures textures,
        List<String> problems, Map<String, String> forcedOptions, Map<String, String> forcedOriginals) {

    static LumenLoadedPack none() {
        return new LumenLoadedPack(null, null, null, LumenGbufferLayout.defaults(), false, null,
                LumenPackTextures.NONE, List.of(), null, Map.of());
    }

    static LumenLoadedPack load(Path directory, String name, Map<String, String> macros,
            Set<LumenIrisFeature> supportedFeatures, List<LumenPackCompatMapping> explicitMappings,
            boolean isUpscaling) {
        LumenPackSource source = null;
        try {
            Path packPath = directory.resolve(name);
            source = LumenPackLoader.open(packPath);
            LumenOptionStore.SavedSettings stored = LumenOptionStore.read(directory, name);
            LumenPack loaded = LumenPackLoader.load(source, Map.of(), stored.values(), stored.profile(), macros,
                    supportedFeatures);
            if (loaded.isNative()) {
                return new LumenLoadedPack(name, loaded, null, LumenGbufferLayout.lumenStandard(), false, source,
                        LumenPackTextures.read(loaded, source), List.of(), null, Map.of());
            }
            List<LumenPackCompatMapping> packMappings = new ArrayList<>(explicitMappings);
            Map<String, List<LumenSourcePatch>> patches = LumenPackCompat.section(packPath, loaded, packMappings,
                    LumenCompatSections.PATCHES);
            if (patches != null) {
                source = new LumenPatchedPackSource(source, patches);
                loaded = LumenPackLoader.load(source, Map.of(), stored.values(), stored.profile(), macros,
                        supportedFeatures);
            }
            List<LumenPackCompatMapping> mappings = new ArrayList<>();
            mappings.add(LumenInferredCompat.mapping(LumenPackKey.of(name), loaded.options(), source));
            mappings.addAll(packMappings);
            LumenPackSource openSource = source;
            Map<String, String> defaults = LumenPackCompat.section(packPath, loaded, mappings,
                    LumenCompatSections.DEFAULTS);
            Map<String, String> optionDefaults = defaults == null ? Map.of() : defaults;
            Map<String, String> temporalOptions = isUpscaling
                    ? LumenPackCompat.section(packPath, loaded, mappings, LumenCompatSections.TEMPORAL_UPSCALE)
                    : null;
            boolean hasTemporalOptions = temporalOptions != null && !temporalOptions.isEmpty();
            Map<String, String> values = hasTemporalOptions ? withOverrides(stored.values(), temporalOptions)
                    : stored.values();
            if (hasTemporalOptions || !optionDefaults.isEmpty()) {
                loaded = LumenPackLoader.load(source, optionDefaults, values, stored.profile(), macros,
                        supportedFeatures);
            }
            Map<String, String> baseValues = values;
            LumenElementVariantPacks elementVariants = LumenPackCompat.elementVariants(packPath, loaded, mappings,
                    overrides -> LumenPackLoader.load(openSource, optionDefaults, withOverrides(baseValues, overrides),
                            stored.profile(), macros, supportedFeatures),
                    Util.backgroundExecutor());
            LumenGbufferLayout gbuffer = LumenPackCompat.section(packPath, loaded, mappings,
                    LumenCompatSections.GBUFFER);
            if (gbuffer == null) {
                gbuffer = LumenGbufferLayout.defaults();
            }
            boolean appliesSkyColor = Boolean.TRUE.equals(LumenPackCompat.section(packPath, loaded, mappings,
                    LumenCompatSections.APPLIES_SKY_COLOR));
            Map<String, String> originals = new HashMap<>();
            if (temporalOptions != null) {
                for (String option : temporalOptions.keySet()) {
                    String original = stored.values().get(option);
                    if (original != null) {
                        originals.put(option, original);
                    }
                }
            }
            return new LumenLoadedPack(name, loaded, elementVariants, gbuffer, appliesSkyColor, source,
                    LumenPackTextures.read(loaded, source), List.of(), temporalOptions, originals);
        } catch (Exception exception) {
            if (source != null) {
                source.close();
            }
            ChaosLumen.LOGGER.error("Cannot load shader pack {}", name, exception);
            String message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
            return new LumenLoadedPack(name, null, null, LumenGbufferLayout.defaults(), false, null,
                    LumenPackTextures.NONE, List.of(message.split("\n")), null, Map.of());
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

    void closeSource() {
        if (this.source != null) {
            this.source.close();
        }
    }
}
