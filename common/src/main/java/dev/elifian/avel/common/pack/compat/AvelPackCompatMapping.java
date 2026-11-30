package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.pack.AvelPackKey;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public record AvelPackCompatMapping(String origin, String packKey, List<String> versions, List<String> packSha256, Map<AvelCompatSection<?>, Object> sections) {
    private static final String VERSION_PART_SEPARATOR = ".";

    public record ElementMapping(AvelSkyElement element, Map<AvelElementMode, Map<String, String>> optionsByMode) {
    }

    // sections are parsed per AvelCompatSection, so each key holds a value of its own T
    @SuppressWarnings("unchecked")
    public <T> T section(AvelCompatSection<T> section) {
        return (T) this.sections.get(section);
    }

    public String rejectionReason(String packFileName, Supplier<String> packFileSha256) {
        String packVersion = AvelPackKey.version(packFileName);
        if (!matchesVersion(packVersion)) return "pack version '" + packVersion + "' is not one of " + this.versions;
        if (!this.packSha256.isEmpty() && !this.packSha256.contains(packFileSha256.get())) {
            return "the pack file's SHA-256 is not one of " + this.packSha256;
        }
        return null;
    }

    private boolean matchesVersion(String packVersion) {
        if (this.versions.isEmpty()) return true;
        for (String version : this.versions) {
            if (packVersion.equals(version) || packVersion.startsWith(version + VERSION_PART_SEPARATOR)) return true;
        }
        return false;
    }
}
