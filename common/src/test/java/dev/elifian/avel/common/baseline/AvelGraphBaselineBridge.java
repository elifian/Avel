package dev.elifian.avel.common.baseline;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Public entry to the package-private baseline loader and driver for the render graph parity tests. */
public final class AvelGraphBaselineBridge {
    public record LoadedPack(AvelPack pack, AvelGbufferLayout gbuffer, int maxGlslVersion) {
    }

    /** Folder of a pack's baseline that holds the reference frame facts; the GLSL baseline ignores it. */
    public static final String FRAME_FOLDER = AvelBaselineFiles.FRAME_FOLDER;

    private static final Map<String, Integer> RANKS = Map.of("potato", 0, "verylow", 0, "minimum", 0, "low", 1, "medium", 2, "default", 2, "high", 3, "ultra", 4, "extreme", 4, "max", 4);

    private AvelGraphBaselineBridge() {
    }

    /** Profile names of a pack, from the lowest tier to the highest, as the baseline picks its two profile variants. */
    public static List<String> lowestAndHighestProfiles(Path packPath) throws IOException, AvelPackException {
        List<String> profiles = List.copyOf(load(packPath, null).pack().properties().profiles().keySet());
        List<String> tiers = profiles.stream().filter(profile -> RANKS.containsKey(profile.toLowerCase(Locale.ROOT))).sorted(Comparator.comparingInt((String profile) -> RANKS.get(profile.toLowerCase(Locale.ROOT))).thenComparing(Comparator.naturalOrder())).toList();
        List<String> ranked = tiers.isEmpty() ? profiles.stream().sorted().toList() : tiers;
        if (ranked.isEmpty()) return List.of();
        return ranked.size() == 1 ? List.of(ranked.get(0)) : List.of(ranked.get(0), ranked.get(ranked.size() - 1));
    }

    /** Pack folders of the baseline directory whose name contains the filter. */
    public static List<Path> packs(Path baselineDir, String filter) throws IOException {
        return AvelBaselinePacks.discover(baselineDir, filter).stream().map(AvelBaselinePacks.Pack::path).toList();
    }

    /** Folder name of a pack in the baseline directory. */
    public static String slug(Path packPath) {
        return AvelBaselinePacks.slug(packPath.getFileName().toString());
    }

    /** Loads a pack as the baseline does for the compute capable driver, which is the one that sees every program. */
    public static LoadedPack load(Path packPath, String profile) throws IOException, AvelPackException {
        AvelBaselineDriver driver = AvelBaselineDriver.GL46;
        AvelBaselineLoader.Loaded loaded = AvelBaselineLoader.load(packPath, driver, profile);
        return new LoadedPack(loaded.pack(), loaded.gbuffer(), driver.maxGlslVersion());
    }
}
