package dev.elifian.avel.common.runtime.pass;

import dev.elifian.avel.common.runtime.program.AvelProgram;
import java.util.List;

public record AvelPassStep(String name, AvelProgram fullscreenProgram, List<AvelProgram> computePrograms) {
    public boolean hasFullscreenProgram() {
        return this.fullscreenProgram != null;
    }
}
