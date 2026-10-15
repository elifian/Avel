package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackException;
import dev.elifian.chaoslumen.common.pack.load.manifest.LumenManifestLoading;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenEnvironmentMacros;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackFeature;
import dev.elifian.chaoslumen.common.pack.source.LumenDirectoryPackSource;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import dev.elifian.chaoslumen.common.pack.source.LumenZipPackSource;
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

public final class LumenPackLoader {
//#if MC >= 1.21.1
    public static final int MC_VERSION = 12101;
//#else
    //$$ public static final int MC_VERSION = 12001;
//#endif

    private static final String ZIP_EXTENSION = ".zip";

    private LumenPackLoader() {
    }

    public static List<String> discover(Path shaderpacksDir) {
        List<String> packNames = new ArrayList<>();
        if (!Files.isDirectory(shaderpacksDir)) {
            return packNames;
        }
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(shaderpacksDir)) {
            for (Path entry : entries) {
                if (isPack(entry)) {
                    packNames.add(entry.getFileName().toString());
                }
            }
        } catch (IOException exception) {
            return packNames;
        }
        packNames.sort(String.CASE_INSENSITIVE_ORDER);
        return packNames;
    }

    public static LumenPackSource open(Path packPath) throws IOException {
        if (Files.isDirectory(packPath)) {
            return new LumenDirectoryPackSource(packPath);
        }
        if (Files.isRegularFile(packPath)) {
            return new LumenZipPackSource(packPath);
        }
        throw new NoSuchFileException(packPath.toString());
    }

    public static LumenPack load(LumenPackSource source, Map<String, String> optionValues, String profile)
            throws LumenPackException {
        return load(source, Map.of(), optionValues, profile, Map.of(), LumenPackFeature.all());
    }

    public static LumenPack load(LumenPackSource source, Map<String, String> optionDefaults,
            Map<String, String> optionValues, String profile, Map<String, String> environmentMacros,
            Set<LumenPackFeature> supportedFeatures) throws LumenPackException {
        Map<String, String> environment = LumenEnvironmentMacros.standardWithOverrides(environmentMacros,
                supportedFeatures);
        try {
            if (LumenManifestLoading.isManifestPack(source)) {
                return new LumenManifestLoading(source, environment).load(optionDefaults, optionValues, profile);
            }
            return new LumenPackLoading(source, environment, supportedFeatures).load(optionDefaults, optionValues,
                    profile);
        } catch (IOException exception) {
            throw new LumenPackException("Cannot read shader pack " + source.name() + ": " + exception, exception);
        }
    }

    public static Map<String, String> glMacros(String vendor, String renderer, int glVersion, int glslVersion) {
        return LumenEnvironmentMacros.forDriver(vendor, renderer, glVersion, glslVersion);
    }

    private static boolean isPack(Path entry) {
        if (Files.isDirectory(entry)) {
            return LumenDirectoryPackSource.isPack(entry);
        }
        return isZipFileName(entry) && LumenZipPackSource.isPack(entry);
    }

    private static boolean isZipFileName(Path entry) {
        return entry.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ZIP_EXTENSION);
    }
}
