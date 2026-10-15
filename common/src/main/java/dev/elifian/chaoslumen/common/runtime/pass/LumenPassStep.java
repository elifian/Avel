package dev.elifian.chaoslumen.common.runtime.pass;

import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import java.util.List;

public record LumenPassStep(String name, LumenProgram fullscreenProgram, List<LumenProgram> computePrograms) {
    public boolean hasFullscreenProgram() {
        return this.fullscreenProgram != null;
    }
}
