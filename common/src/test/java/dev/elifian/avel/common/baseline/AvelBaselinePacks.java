package dev.elifian.avel.common.baseline;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The classic packs the baseline covers: zips in the dev run folder and one copy of each ComplementaryUnbound zip from Prism. */
final class AvelBaselinePacks {
    record Pack(String slug, Path path) {
    }

    private static final String ZIP_EXTENSION = ".zip";
    private static final String PRISM_PACK_NAME = "ComplementaryUnbound";

    private AvelBaselinePacks() {
    }

    /** {@code baselineDir} is run/iris-baseline; the dev packs live in its sibling run/neoforge-1.21.1/shaderpacks. */
    static List<Pack> discover(Path baselineDir, String nameFilter) throws IOException {
        Map<String, Path> byFileName = new TreeMap<>();
        for (Path zip : zipsIn(baselineDir.resolveSibling("neoforge-1.21.1/shaderpacks"))) byFileName.putIfAbsent(zip.getFileName().toString(), zip);
        Path instances = Path.of(System.getProperty("user.home"), ".local/share/PrismLauncher/instances");
        if (Files.isDirectory(instances)) {
            for (Path instance : sorted(instances)) {
                for (Path zip : zipsIn(instance.resolve("minecraft/shaderpacks"))) {
                    if (zip.getFileName().toString().contains(PRISM_PACK_NAME)) byFileName.putIfAbsent(zip.getFileName().toString(), zip);
                }
            }
        }
        List<Pack> packs = new ArrayList<>();
        Map<String, Integer> slugUses = new HashMap<>();
        for (Path zip : byFileName.values()) {
            String slug = slug(zip.getFileName().toString());
            if (!nameFilter.isEmpty() && !slug.contains(nameFilter)) continue;
            if (slugUses.merge(slug, 1, Integer::sum) > 1) throw new IllegalStateException("Two packs share the folder name " + slug);
            packs.add(new Pack(slug, zip));
        }
        return packs;
    }

    static String slug(String fileName) {
        String name = fileName.endsWith(ZIP_EXTENSION) ? fileName.substring(0, fileName.length() - ZIP_EXTENSION.length()) : fileName;
        return name.replaceAll("[^A-Za-z0-9._+-]+", "_").replaceAll("^_+|_+$", "");
    }

    private static List<Path> zipsIn(Path folder) throws IOException {
        List<Path> zips = new ArrayList<>();
        for (Path entry : sorted(folder)) {
            if (Files.isRegularFile(entry) && entry.getFileName().toString().endsWith(ZIP_EXTENSION)) zips.add(entry);
        }
        return zips;
    }

    private static List<Path> sorted(Path folder) throws IOException {
        List<Path> entries = new ArrayList<>();
        if (!Files.isDirectory(folder)) return entries;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
            for (Path entry : stream) entries.add(entry);
        }
        entries.sort(null);
        return entries;
    }
}
