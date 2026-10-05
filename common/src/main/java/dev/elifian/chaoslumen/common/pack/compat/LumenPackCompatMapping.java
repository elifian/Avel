package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.pack.LumenPackKey;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public record LumenPackCompatMapping(String origin, String packKey, List<String> versions, List<String> packSha256,
        List<ElementMapping> elements, LumenGbufferLayout gbuffer, Map<String, String> temporalUpscaleOptions) {
    private static final String VERSION_PART_SEPARATOR = ".";

    public record ElementMapping(LumenSkyElement element, Map<LumenElementMode, Map<String, String>> optionsByMode) {
    }

    public String rejectionReason(String packFileName, Supplier<String> packFileSha256, LumenOptionSet packOptions) {
        String packVersion = LumenPackKey.version(packFileName);
        if (!matchesVersion(packVersion)) {
            return "pack version '" + packVersion + "' is not one of " + this.versions;
        }
        if (!this.packSha256.isEmpty() && !this.packSha256.contains(packFileSha256.get())) {
            return "the pack file's SHA-256 is not one of " + this.packSha256;
        }
        String optionProblem = firstUnacceptedOption(packOptions);
        if (optionProblem == null && this.temporalUpscaleOptions != null) {
            optionProblem = firstUnacceptedOption(this.temporalUpscaleOptions, packOptions);
        }
        return optionProblem != null ? optionProblem : firstConflictBetweenElements();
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

    private String firstUnacceptedOption(LumenOptionSet packOptions) {
        for (ElementMapping mapping : this.elements) {
            for (Map<String, String> options : mapping.optionsByMode().values()) {
                String problem = firstUnacceptedOption(options, packOptions);
                if (problem != null) {
                    return problem;
                }
            }
        }
        return null;
    }

    private static final String PROGRAM_PREFIX = "program.";
    private static final String DISABLED_PROGRAM = "false";

    private static String firstUnacceptedOption(Map<String, String> options, LumenOptionSet packOptions) {
        for (Map.Entry<String, String> option : options.entrySet()) {
            if (option.getKey().startsWith(PROGRAM_PREFIX)) {
                if (!option.getValue().equals(DISABLED_PROGRAM)) {
                    return "program toggle " + option.getKey() + " can only be 'false'";
                }
                continue;
            }
            LumenOption declared = packOptions.options().get(option.getKey());
            if (declared == null) {
                return "option " + option.getKey() + " is not declared by the pack";
            }
            if (!declared.accepts(option.getValue())) {
                return "option " + option.getKey() + " does not accept '" + option.getValue() + "'";
            }
        }
        return null;
    }

    private String firstConflictBetweenElements() {
        Map<String, List<OptionSetting>> settingsByOption = new HashMap<>();
        for (ElementMapping mapping : this.elements) {
            for (Map<String, String> options : mapping.optionsByMode().values()) {
                String conflict = firstConflict(mapping.element(), options, settingsByOption);
                if (conflict != null) {
                    return conflict;
                }
            }
        }
        return null;
    }

    private static String firstConflict(LumenSkyElement element, Map<String, String> options,
            Map<String, List<OptionSetting>> settingsByOption) {
        for (Map.Entry<String, String> option : options.entrySet()) {
            OptionSetting setting = new OptionSetting(element, option.getValue());
            List<OptionSetting> earlierSettings = settingsByOption.computeIfAbsent(option.getKey(),
                    name -> new ArrayList<>());
            OptionSetting conflicting = setting.firstConflictIn(earlierSettings);
            if (conflicting != null) {
                return conflicting.element() + " and " + element + " set option " + option.getKey()
                        + " to different values";
            }
            earlierSettings.add(setting);
        }
        return null;
    }

    private record OptionSetting(LumenSkyElement element, String value) {
        OptionSetting firstConflictIn(List<OptionSetting> settings) {
            for (OptionSetting other : settings) {
                boolean canBeActiveTogether = other.element != this.element;
                if (canBeActiveTogether && !other.value.equals(this.value)) {
                    return other;
                }
            }
            return null;
        }
    }
}
