package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class AvelDimensionFolderScanner {
    private static final String SHADERS_PREFIX = "shaders/";
    private static final String ROOT_FOLDER_NAME = "";
    private static final List<AvelDimension> VANILLA_DIMENSION_ORDER = List.of(AvelDimension.OVERWORLD, AvelDimension.NETHER, AvelDimension.END);
    private static final int CUSTOM_DIMENSION_PRIORITY = VANILLA_DIMENSION_ORDER.size();
    private static final int ROOT_PRIORITY = CUSTOM_DIMENSION_PRIORITY + 1;

    private AvelDimensionFolderScanner() {
    }

    public static List<AvelDimensionFolder> scan(List<String> shaderPaths, Set<String> listedFolders) {
        Map<String, Map<String, Map<AvelShaderStage, String>>> pathsByFolderAndStem = new TreeMap<>();
        for (String path : shaderPaths) {
            ProgramFile programFile = ProgramFile.parse(path);
            if (programFile != null && isDimensionFolder(programFile.folderName(), listedFolders)) {
                pathsByFolderAndStem.computeIfAbsent(programFile.folderName(), folderName -> new TreeMap<>()).computeIfAbsent(programFile.stem(), stem -> new EnumMap<>(AvelShaderStage.class)).put(programFile.stage(), path);
            }
        }
        List<AvelDimensionFolder> folders = new ArrayList<>();
        for (Map.Entry<String, Map<String, Map<AvelShaderStage, String>>> entry : pathsByFolderAndStem.entrySet()) {
            AvelDimensionFolder folder = toDimensionFolder(entry.getKey(), entry.getValue());
            if (folder.hasAnyProgram()) folders.add(folder);
        }
        folders.sort(Comparator.comparingInt(folder -> loadingPriority(folder.dimension())));
        return folders;
    }

    private static boolean isDimensionFolder(String folderName, Set<String> listedFolders) {
        AvelDimension dimension = dimensionOf(folderName);
        return dimension.equals(AvelDimension.ROOT) || VANILLA_DIMENSION_ORDER.contains(dimension) || listedFolders.contains(folderName);
    }

    private static AvelDimensionFolder toDimensionFolder(String folderName, Map<String, Map<AvelShaderStage, String>> pathsByStem) {
        List<AvelProgramFileSet> fileSets = new ArrayList<>(pathsByStem.size());
        for (Map.Entry<String, Map<AvelShaderStage, String>> entry : pathsByStem.entrySet()) {
            fileSets.add(new AvelProgramFileSet(entry.getKey(), entry.getValue()));
        }
        return new AvelDimensionFolder(dimensionOf(folderName), fileSets);
    }

    private static AvelDimension dimensionOf(String folderName) {
        if (folderName.equals(ROOT_FOLDER_NAME)) {
            return AvelDimension.ROOT;
        }
        return new AvelDimension(folderName);
    }

    private static int loadingPriority(AvelDimension dimension) {
        int vanillaIndex = VANILLA_DIMENSION_ORDER.indexOf(dimension);
        if (vanillaIndex >= 0) {
            return vanillaIndex;
        }
        if (dimension.equals(AvelDimension.ROOT)) {
            return ROOT_PRIORITY;
        }
        return CUSTOM_DIMENSION_PRIORITY;
    }

    private record ProgramFile(String folderName, String stem, AvelShaderStage stage) {
        private static final char FOLDER_SEPARATOR = '/';
        private static final char EXTENSION_SEPARATOR = '.';
        private static final int NOT_FOUND = -1;

        static ProgramFile parse(String path) {
            String relativePath = path.substring(SHADERS_PREFIX.length());
            String[] segments = relativePath.split(String.valueOf(FOLDER_SEPARATOR));
            String fileName = segments[segments.length - 1];
            int extensionStart = fileName.lastIndexOf(EXTENSION_SEPARATOR);
            if (extensionStart == NOT_FOUND) {
                return null;
            }
            AvelShaderStage stage = stageForExtension(fileName.substring(extensionStart + 1));
            if (stage == null) {
                return null;
            }
            String stem = fileName.substring(0, extensionStart);
            return switch (segments.length) {
                case 1 -> new ProgramFile(ROOT_FOLDER_NAME, stem, stage);
                case 2 -> new ProgramFile(segments[0], stem, stage);
                default -> null;
            };
        }

        private static AvelShaderStage stageForExtension(String extension) {
            for (AvelShaderStage stage : AvelShaderStage.values()) {
                if (stage.extension().equals(extension)) {
                    return stage;
                }
            }
            return null;
        }
    }
}
