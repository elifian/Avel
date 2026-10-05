package dev.elifian.chaoslumen.common.pack.option;

import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;

record LumenOptionDeclaration(LumenOption option, boolean isCommentedOut, int declarationStart, int valueStart,
        int valueEnd) {
    private static final int NO_VALUE_POSITION = -1;

    static LumenOptionDeclaration toggle(LumenOption option, boolean isCommentedOut, int declarationStart) {
        return new LumenOptionDeclaration(option, isCommentedOut, declarationStart, NO_VALUE_POSITION,
                NO_VALUE_POSITION);
    }

    static LumenOptionDeclaration valued(LumenOption option, int declarationStart, int valueStart, int valueEnd) {
        return new LumenOptionDeclaration(option, false, declarationStart, valueStart, valueEnd);
    }
}
