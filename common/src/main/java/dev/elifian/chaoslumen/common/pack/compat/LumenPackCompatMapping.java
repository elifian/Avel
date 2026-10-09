package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.pack.LumenPackKey;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public record LumenPackCompatMapping(String origin, String packKey, List<String> versions, List<String> packSha256,
        Map<LumenCompatSection<?>, Object> sections) {
    private static final String VERSION_PART_SEPARATOR = ".";

    public record ElementMapping(LumenSkyElement element, Map<LumenElementMode, Map<String, String>> optionsByMode) {
    }

    @SuppressWarnings("unchecked")
    public <T> T section(LumenCompatSection<T> section) {
        return (T) this.sections.get(section);
    }

    public String rejectionReason(String packFileName, Supplier<String> packFileSha256) {
        String packVersion = LumenPackKey.version(packFileName);
        if (!matchesVersion(packVersion)) {
            return "pack version '" + packVersion + "' is not one of " + this.versions;
        }
        if (!this.packSha256.isEmpty() && !this.packSha256.contains(packFileSha256.get())) {
            return "the pack file's SHA-256 is not one of " + this.packSha256;
        }
        return null;
    }

    private boolean matchesVersion(String packVersion) {
        if (this.versions.isEmpty()) {
            return true;
        }
        for (String version : this.versions) {
            if (packVersion.equals(version) || packVersion.startsWith(version + VERSION_PART_SEPARATOR)) {
                return true;
            }
        }
        return false;
    }
}
