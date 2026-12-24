package dev.elifian.avel.common.pack.load;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.manifest.AvelNativeLoading;
import dev.elifian.avel.common.pack.load.manifest.AvelPackManifest;
import dev.elifian.avel.common.pack.load.preprocess.AvelEnvironmentMacros;
import dev.elifian.avel.common.pack.load.reuse.AvelPackLoadReuse;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.source.AvelDirectoryPackSource;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.pack.source.AvelZipPackSource;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AvelPackLoader {
//#if MC >= 1.21.1
    public static final int MC_VERSION = 12101;
//#else
    //$$ public static final int MC_VERSION = 12001;
//#endif

    private static final String ZIP_EXTENSION = ".zip";

    private AvelPackLoader() {
    }

    public static List<String> discover(Path shaderpacksDir) {
        List<String> packNames = new ArrayList<>();
        if (!Files.isDirectory(shaderpacksDir)) return packNames;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(shaderpacksDir)) {
            for (Path entry : entries) {
                if (isPack(entry)) packNames.add(entry.getFileName().toString());
            }
        } catch (IOException exception) {
            return packNames;
        }
        packNames.sort(String.CASE_INSENSITIVE_ORDER);
        return packNames;
    }

    public static AvelPackSource open(Path packPath) throws IOException {
        if (Files.isDirectory(packPath)) return new AvelDirectoryPackSource(packPath);
        if (Files.isRegularFile(packPath)) return new AvelZipPackSource(packPath);
        throw new NoSuchFileException(packPath.toString());
    }

    public static AvelPack load(AvelPackSource source, Map<String, String> optionValues, String profile) throws AvelPackException {
        return load(source, Map.of(), optionValues, profile, Map.of(), AvelPackFeature.all());
    }

    public static AvelPack load(AvelPackSource source, Map<String, String> optionDefaults, Map<String, String> optionValues, String profile, Map<String, String> environmentMacros, Set<AvelPackFeature> supportedFeatures) throws AvelPackException {
        return load(source, optionDefaults, optionValues, profile, environmentMacros, supportedFeatures, AvelPackLoadReuse.DISABLED);
    }

    public static AvelPack load(AvelPackSource source, Map<String, String> optionDefaults, Map<String, String> optionValues, String profile, Map<String, String> environmentMacros, Set<AvelPackFeature> supportedFeatures, AvelPackLoadReuse reuse) throws AvelPackException {
        Map<String, String> environment = AvelEnvironmentMacros.standardWithOverrides(environmentMacros, supportedFeatures);
        try {
            if (AvelPackManifest.isIn(source)) return AvelNativeLoading.load(source, optionDefaults, optionValues, profile);
            return new AvelPackLoading(source, environment, supportedFeatures, reuse).load(optionDefaults, optionValues, profile);
        } catch (IOException exception) {
            throw new AvelPackException("Cannot read shader pack " + source.name() + ": " + exception, exception);
        }
    }

    public static Map<String, String> glMacros(String vendor, String renderer, int glVersion, int glslVersion) {
        return AvelEnvironmentMacros.forDriver(vendor, renderer, glVersion, glslVersion);
    }

    private static boolean isPack(Path entry) {
        if (Files.isDirectory(entry)) return AvelDirectoryPackSource.isPack(entry);
        return isZipFileName(entry) && AvelZipPackSource.isPack(entry);
    }

    private static boolean isZipFileName(Path entry) {
        return entry.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ZIP_EXTENSION);
    }
}
