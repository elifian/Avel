package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.program.AvelDimension;
import java.util.List;

public record AvelDimensionFolder(AvelDimension dimension, List<AvelProgramFileSet> fileSets) {
    boolean hasAnyProgram() {
        for (AvelProgramFileSet fileSet : this.fileSets) {
            if (fileSet.isProgramOrProgramStage()) {
                return true;
            }
        }
        return false;
    }
}
