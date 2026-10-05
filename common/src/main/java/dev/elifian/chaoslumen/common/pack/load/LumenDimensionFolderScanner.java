package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class LumenDimensionFolderScanner {
    private static final String SHADERS_PREFIX = "shaders/";
    private static final String ROOT_FOLDER_NAME = "";
    private static final List<LumenDimension> VANILLA_DIMENSION_ORDER = List.of(LumenDimension.OVERWORLD,
            LumenDimension.NETHER, LumenDimension.END);
    private static final int CUSTOM_DIMENSION_PRIORITY = VANILLA_DIMENSION_ORDER.size();
    private static final int ROOT_PRIORITY = CUSTOM_DIMENSION_PRIORITY + 1;

    private LumenDimensionFolderScanner() {
    }

    static List<LumenDimensionFolder> scan(List<String> shaderPaths) {
        Map<String, Map<String, Map<LumenShaderStage, String>>> pathsByFolderAndStem = new TreeMap<>();
        for (String path : shaderPaths) {
            ProgramFile programFile = ProgramFile.parse(path);
            if (programFile != null) {
                pathsByFolderAndStem.computeIfAbsent(programFile.folderName(), folderName -> new TreeMap<>())
                        .computeIfAbsent(programFile.stem(), stem -> new EnumMap<>(LumenShaderStage.class))
                        .put(programFile.stage(), path);
            }
        }
        List<LumenDimensionFolder> folders = new ArrayList<>();
        for (Map.Entry<String, Map<String, Map<LumenShaderStage, String>>> entry : pathsByFolderAndStem.entrySet()) {
            LumenDimensionFolder folder = toDimensionFolder(entry.getKey(), entry.getValue());
            if (folder.hasAnyProgram()) {
                folders.add(folder);
            }
        }
        folders.sort(Comparator.comparingInt(folder -> loadingPriority(folder.dimension())));
        return folders;
    }

    private static LumenDimensionFolder toDimensionFolder(String folderName,
            Map<String, Map<LumenShaderStage, String>> pathsByStem) {
        List<LumenProgramFileSet> fileSets = new ArrayList<>(pathsByStem.size());
        for (Map.Entry<String, Map<LumenShaderStage, String>> entry : pathsByStem.entrySet()) {
            fileSets.add(new LumenProgramFileSet(entry.getKey(), entry.getValue()));
        }
        return new LumenDimensionFolder(dimensionOf(folderName), fileSets);
    }

    private static LumenDimension dimensionOf(String folderName) {
        if (folderName.equals(ROOT_FOLDER_NAME)) {
            return LumenDimension.ROOT;
        }
        return new LumenDimension(folderName);
    }

    private static int loadingPriority(LumenDimension dimension) {
        int vanillaIndex = VANILLA_DIMENSION_ORDER.indexOf(dimension);
        if (vanillaIndex >= 0) {
            return vanillaIndex;
        }
        if (dimension.equals(LumenDimension.ROOT)) {
            return ROOT_PRIORITY;
        }
        return CUSTOM_DIMENSION_PRIORITY;
    }

    private record ProgramFile(String folderName, String stem, LumenShaderStage stage) {
        private static final char FOLDER_SEPARATOR = '/';
        private static final char EXTENSION_SEPARATOR = '.';
        private static final int NOT_FOUND = -1;

        static ProgramFile parse(String path) {
            String relativePath = path.substring(SHADERS_PREFIX.length());
            int folderEnd = relativePath.indexOf(FOLDER_SEPARATOR);
            if (isNestedBelowDimensionFolder(relativePath, folderEnd)) {
                return null;
            }
            String folderName = folderEnd == NOT_FOUND ? ROOT_FOLDER_NAME : relativePath.substring(0, folderEnd);
            String fileName = relativePath.substring(folderEnd + 1);
            int extensionStart = fileName.lastIndexOf(EXTENSION_SEPARATOR);
            if (extensionStart == NOT_FOUND) {
                return null;
            }
            LumenShaderStage stage = stageForExtension(fileName.substring(extensionStart + 1));
            if (stage == null) {
                return null;
            }
            return new ProgramFile(folderName, fileName.substring(0, extensionStart), stage);
        }

        private static boolean isNestedBelowDimensionFolder(String relativePath, int folderEnd) {
            return folderEnd != NOT_FOUND && relativePath.indexOf(FOLDER_SEPARATOR, folderEnd + 1) != NOT_FOUND;
        }

        private static LumenShaderStage stageForExtension(String extension) {
            for (LumenShaderStage stage : LumenShaderStage.values()) {
                if (stage.extension().equals(extension)) {
                    return stage;
                }
            }
            return null;
        }
    }
}
