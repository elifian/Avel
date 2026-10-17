package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.util.Map;

record AvelProgramFileSet(String stem, Map<AvelShaderStage, String> pathsByStage) {
    private static final char STAGE_SUFFIX_SEPARATOR = '_';
    private static final int STAGE_SUFFIX_LENGTH = 2;

    boolean has(AvelShaderStage stage) {
        return this.pathsByStage.containsKey(stage);
    }

    String pathOf(AvelShaderStage stage) {
        return this.pathsByStage.get(stage);
    }

    boolean isProgramOrProgramStage() {
        if (AvelProgramId.parse(this.stem) != null) {
            return true;
        }
        return hasStageSuffix() && AvelProgramId.parse(stemWithoutStageSuffix()) != null;
    }

    boolean hasStageSuffix() {
        return this.stem.length() > STAGE_SUFFIX_LENGTH
                && this.stem.charAt(this.stem.length() - STAGE_SUFFIX_LENGTH) == STAGE_SUFFIX_SEPARATOR;
    }

    char stageSuffix() {
        return this.stem.charAt(this.stem.length() - 1);
    }

    String stemWithoutStageSuffix() {
        return this.stem.substring(0, this.stem.length() - STAGE_SUFFIX_LENGTH);
    }
}
