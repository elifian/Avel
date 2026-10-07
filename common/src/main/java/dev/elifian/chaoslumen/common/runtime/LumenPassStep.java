package dev.elifian.chaoslumen.common.runtime;

import java.util.List;

record LumenPassStep(String name, LumenProgram fullscreenProgram, List<LumenProgram> computePrograms) {
    boolean hasFullscreenProgram() {
        return this.fullscreenProgram != null;
    }
}
