package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind.Group;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.LumenDirectiveParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class LumenComputeChainAssembler {
    private final LumenProgramNames names;
    private final LumenProgramToggles toggles;
    private final LumenStageSourceReader stageReader;

    LumenComputeChainAssembler(LumenProgramNames names, LumenProgramToggles toggles,
            LumenStageSourceReader stageReader) {
        this.names = names;
        this.toggles = toggles;
        this.stageReader = stageReader;
    }

    Map<LumenProgramId, LumenComputeChain> assemble(LumenDimensionFolder folder, Map<String, String> constants)
            throws IOException {
        Map<LumenProgramId, LumenComputeChain> chains = new LinkedHashMap<>();
        for (Map.Entry<LumenProgramId, List<ComputeStageFile>> entry : enabledStageFilesByProgram(folder).entrySet()) {
            LumenProgramId id = entry.getKey();
            chains.put(id, assembleChain(folder.dimension(), id, entry.getValue(), constants));
        }
        return chains;
    }

    private Map<LumenProgramId, List<ComputeStageFile>> enabledStageFilesByProgram(LumenDimensionFolder folder) {
        Map<LumenProgramId, List<ComputeStageFile>> stageFilesByProgram = new TreeMap<>(
                LumenDimensionProgramAssembler.PIPELINE_ORDER);
        for (LumenProgramFileSet files : folder.fileSets()) {
            ComputeStageFile stageFile = ComputeStageFile.of(files, this.names);
            if (stageFile != null && isEnabled(folder.dimension(), stageFile)) {
                stageFilesByProgram.computeIfAbsent(stageFile.programId(), id -> new ArrayList<>()).add(stageFile);
            }
        }
        return stageFilesByProgram;
    }

    private boolean isEnabled(LumenDimension dimension, ComputeStageFile stageFile) {
        return this.toggles.isEnabled(dimension, stageFile.programStem())
                && this.toggles.isEnabled(dimension, stageFile.stem());
    }

    private LumenComputeChain assembleChain(LumenDimension dimension, LumenProgramId id,
            List<ComputeStageFile> stageFiles, Map<String, String> constants) throws IOException {
        stageFiles.sort(Comparator.comparingInt(ComputeStageFile::order));
        List<LumenProgramSource> stages = new ArrayList<>(stageFiles.size());
        for (ComputeStageFile stageFile : stageFiles) {
            String text = this.stageReader.readCollectingConstants(stageFile.path(), LumenShaderStage.COMPUTE,
                    constants);
            Map<LumenShaderStage, String> stageTexts = Map.of(LumenShaderStage.COMPUTE, text);
            stages.add(new LumenProgramSource(dimension, id, stageFile.stem(), stageTexts,
                    LumenDirectiveParser.parse(stageTexts)));
        }
        return new LumenComputeChain(id, List.copyOf(stages));
    }

    private record ComputeStageFile(LumenProgramId programId, String programStem, String stem, int order,
            String path) {
        private static final int MAIN_STAGE_ORDER = 0;
        private static final char FIRST_SUFFIX = 'a';
        private static final char LAST_SUFFIX = 'z';

        static ComputeStageFile of(LumenProgramFileSet files, LumenProgramNames names) {
            String path = files.pathOf(LumenShaderStage.COMPUTE);
            if (path == null) {
                return null;
            }
            LumenProgramId id = names.idOf(files.stem());
            if (id != null) {
                return isDispatched(id) ? new ComputeStageFile(id, files.stem(), files.stem(), MAIN_STAGE_ORDER, path)
                        : null;
            }
            if (!files.hasStageSuffix() || !isLetterSuffix(files.stageSuffix())) {
                return null;
            }
            String programStem = files.stemWithoutStageSuffix();
            LumenProgramId programId = names.idOf(programStem);
            if (programId == null || !isDispatched(programId)) {
                return null;
            }
            return new ComputeStageFile(programId, programStem, files.stem(), suffixOrder(files.stageSuffix()), path);
        }

        private static boolean isDispatched(LumenProgramId id) {
            Group group = id.kind().group();
            return id.kind() == LumenProgramKind.SHADOW || group != Group.SHADOW && group != Group.GBUFFERS;
        }

        private static boolean isLetterSuffix(char suffix) {
            return suffix >= FIRST_SUFFIX && suffix <= LAST_SUFFIX;
        }

        private static int suffixOrder(char suffix) {
            return suffix - FIRST_SUFFIX + 1;
        }
    }
}
