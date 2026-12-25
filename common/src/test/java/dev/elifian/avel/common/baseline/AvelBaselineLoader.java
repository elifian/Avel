package dev.elifian.avel.common.baseline;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.AvelPackKey;
import dev.elifian.avel.common.pack.compat.AvelCompatSections;
import dev.elifian.avel.common.pack.compat.AvelInferredCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompat;
import dev.elifian.avel.common.pack.compat.AvelPackCompatMapping;
import dev.elifian.avel.common.pack.compat.AvelPackCompatParser;
import dev.elifian.avel.common.pack.compat.AvelPackFile;
import dev.elifian.avel.common.pack.compat.AvelPatchedPackSource;
import dev.elifian.avel.common.pack.compat.AvelSourcePatch;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Loads a classic pack the way the game does: source patches, option defaults and G-buffer layout from compat mappings. */
final class AvelBaselineLoader {
    record Loaded(AvelPack pack, AvelGbufferLayout gbuffer, List<String> compatOrigins, List<String> patchedFiles) {
    }

    private AvelBaselineLoader() {
    }

    static Loaded load(Path packPath, AvelBaselineDriver driver, String profile) throws IOException, AvelPackException {
        Map<String, String> macros = driver.macros();
        AvelPackSource source = AvelPackLoader.open(packPath);
        try {
            AvelPackFile packFile = AvelPackFile.of(packPath);
            AvelPack loaded = AvelPackLoader.load(source, Map.of(), Map.of(), profile, macros, driver.features());
            List<AvelPackCompatMapping> packMappings = packMappings(packPath.getFileName().toString());
            List<AvelSourcePatch> patches = AvelPackCompat.patches(packFile, loaded, packMappings);
            if (!patches.isEmpty()) {
                source = new AvelPatchedPackSource(source, patches);
                loaded = AvelPackLoader.load(source, Map.of(), Map.of(), profile, macros, driver.features());
            }
            List<AvelPackCompatMapping> mappings = new ArrayList<>();
            mappings.add(AvelInferredCompat.mapping(AvelPackKey.of(packPath.getFileName().toString()), loaded, source));
            mappings.addAll(packMappings);
            Map<String, String> defaults = AvelPackCompat.section(packFile, loaded, mappings, AvelCompatSections.DEFAULTS);
            if (defaults != null && !defaults.isEmpty()) {
                loaded = AvelPackLoader.load(source, defaults, Map.of(), profile, macros, driver.features());
            }
            AvelGbufferLayout gbuffer = AvelPackCompat.section(packFile, loaded, mappings, AvelCompatSections.GBUFFER);
            List<String> origins = new ArrayList<>();
            for (AvelPackCompatMapping mapping : mappings) origins.add(mapping.origin());
            List<String> patchedFiles = new ArrayList<>();
            for (AvelSourcePatch patch : patches) patchedFiles.add(patch.files());
            return new Loaded(loaded, gbuffer == null ? AvelGbufferLayout.defaults() : gbuffer, origins, patchedFiles);
        } finally {
            source.close();
        }
    }

    private static List<AvelPackCompatMapping> packMappings(String packFileName) throws IOException {
        String packKey = AvelPackKey.of(packFileName);
        String path = "assets/avel/shaderpacks/" + packKey + "/compat.json";
        try (InputStream input = AvelBaselineLoader.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) return List.of();
            String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            return List.of(AvelPackCompatParser.parse("classpath:" + path, packKey, json));
        }
    }
}
