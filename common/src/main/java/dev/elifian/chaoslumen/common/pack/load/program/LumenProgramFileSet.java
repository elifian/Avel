package dev.elifian.chaoslumen.common.pack.load.program;

import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.util.Map;

record LumenProgramFileSet(String stem, Map<LumenShaderStage, String> pathsByStage) {
    private static final char STAGE_SUFFIX_SEPARATOR = '_';
    private static final int STAGE_SUFFIX_LENGTH = 2;

    boolean has(LumenShaderStage stage) {
        return this.pathsByStage.containsKey(stage);
    }

    String pathOf(LumenShaderStage stage) {
        return this.pathsByStage.get(stage);
    }

    boolean isProgramOrProgramStage() {
        if (LumenProgramId.parse(this.stem) != null) {
            return true;
        }
        return hasStageSuffix() && LumenProgramId.parse(stemWithoutStageSuffix()) != null;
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
