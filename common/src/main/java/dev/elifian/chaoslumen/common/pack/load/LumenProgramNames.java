package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class LumenProgramNames {
    private static final String PROPERTIES_FILE = "shaders.properties";
    private static final String PASSES_PREFIX = "lumen.passes.";
    private static final String SHADERS_PREFIX = "shaders/";
    private static final List<String> PROGRAM_EXTENSIONS = List.of(".vsh", ".tcs", ".tes", ".gsh", ".fsh", ".csh");
    private static final char FOLDER_SEPARATOR = '/';
    private static final String PREFIX_SEPARATOR = "_";
    private static final Pattern PASS_NAME = Pattern.compile("[a-z0-9_]+");
    private static final String MAIN_PROGRAM = "main";
    private static final Pattern COMPUTE_STAGE_SUFFIX = Pattern.compile("_[a-z]$");
    private static final LumenProgramNames IRIS = new LumenProgramNames(null);

    private final Map<LumenProgramKind.Group, Map<String, Integer>> passIndices;

    private LumenProgramNames(Map<LumenProgramKind.Group, Map<String, Integer>> passIndices) {
        this.passIndices = passIndices;
    }

    static LumenProgramNames of(List<String> shaderPaths, LumenPackProperties properties, List<String> problems) {
        return hasStageFolderPrograms(shaderPaths) ? new LumenProgramNames(passIndices(properties.raw(), problems))
                : IRIS;
    }

    private static boolean hasStageFolderPrograms(List<String> shaderPaths) {
        for (String path : shaderPaths) {
            if (!path.startsWith(SHADERS_PREFIX) || PROGRAM_EXTENSIONS.stream().noneMatch(path::endsWith)) {
                continue;
            }
            String[] segments = path.substring(SHADERS_PREFIX.length()).split(String.valueOf(FOLDER_SEPARATOR));
            if (segments.length >= 2 && isStageFolder(segments[segments.length - 2])) {
                return true;
            }
        }
        return false;
    }

    boolean isNative() {
        return this.passIndices != null;
    }

    static boolean isStageFolder(String folderName) {
        return groupOf(folderName) != null || folderName.equals("gbuffers") || folderName.equals("shadow")
                || folderName.equals("dh") || folderName.equals("final");
    }

    LumenProgramId idOf(String name) {
        if (!isNative()) {
            return LumenProgramId.parse(name);
        }
        int separator = name.indexOf(FOLDER_SEPARATOR);
        if (separator < 0) {
            return null;
        }
        String folder = name.substring(0, separator);
        String pass = name.substring(separator + 1);
        LumenProgramKind.Group group = groupOf(folder);
        if (group == null) {
            return LumenProgramId.parse(pass.equals(MAIN_PROGRAM) ? folder : folder + PREFIX_SEPARATOR + pass);
        }
        Integer index = this.passIndices.getOrDefault(group, Map.of()).get(pass);
        return index == null ? null : new LumenProgramId(kindOf(group), index);
    }

    void reportUnlistedPasses(List<String> programNames, List<String> problems) {
        if (!isNative()) {
            return;
        }
        for (String name : programNames) {
            int separator = name.indexOf(FOLDER_SEPARATOR);
            if (separator < 0) {
                problems.add(name + " must be in a stage folder, e.g. final/main or shadow/main");
                continue;
            }
            if (groupOf(name.substring(0, separator)) == null) {
                continue;
            }
            if (idOf(name) == null && idOf(COMPUTE_STAGE_SUFFIX.matcher(name).replaceFirst("")) == null) {
                problems.add(name + " is not listed in " + PROPERTIES_FILE + " under " + PASSES_PREFIX
                        + name.substring(0, separator));
            }
        }
    }

    private static Map<LumenProgramKind.Group, Map<String, Integer>> passIndices(Map<String, String> properties,
            List<String> problems) {
        Map<LumenProgramKind.Group, Map<String, Integer>> indices = new EnumMap<>(LumenProgramKind.Group.class);
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            if (!entry.getKey().startsWith(PASSES_PREFIX)) {
                continue;
            }
            String stage = entry.getKey().substring(PASSES_PREFIX.length());
            LumenProgramKind.Group group = groupOf(stage);
            if (group == null) {
                problems.add(PROPERTIES_FILE + ": " + entry.getKey() + " does not name a stage with ordered passes");
                continue;
            }
            indices.put(group, stagePassIndices(entry.getKey(), entry.getValue().trim().split("\\s+"), problems));
        }
        return indices;
    }

    private static Map<String, Integer> stagePassIndices(String key, String[] names, List<String> problems) {
        Map<String, Integer> indices = new HashMap<>();
        if (names.length > LumenProgramId.MAX_INDEX + 1) {
            problems.add(PROPERTIES_FILE + ": " + key + " has more than " + (LumenProgramId.MAX_INDEX + 1)
                    + " passes");
            return indices;
        }
        for (String name : names) {
            if (!PASS_NAME.matcher(name).matches()) {
                problems.add(PROPERTIES_FILE + ": pass name \"" + name + "\" in " + key
                        + " must use lowercase letters, digits and underscores");
            } else if (indices.putIfAbsent(name, indices.size()) != null) {
                problems.add(PROPERTIES_FILE + ": pass \"" + name + "\" is listed twice in " + key);
            }
        }
        return indices;
    }

    private static LumenProgramKind.Group groupOf(String folderName) {
        for (LumenProgramKind.Group group : LumenProgramKind.Group.values()) {
            if (group.isNumbered() && group.name().toLowerCase(Locale.ROOT).equals(folderName)) {
                return group;
            }
        }
        return null;
    }

    private static LumenProgramKind kindOf(LumenProgramKind.Group group) {
        return LumenProgramKind.byFileName(group.name().toLowerCase(Locale.ROOT));
    }
}
