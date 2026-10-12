package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import java.util.List;

record LumenDimensionFolder(LumenDimension dimension, List<LumenProgramFileSet> fileSets) {
    boolean hasAnyProgram() {
        for (LumenProgramFileSet fileSet : this.fileSets) {
            if (fileSet.isProgramOrProgramStage()) {
                return true;
            }
        }
        return false;
    }
}
