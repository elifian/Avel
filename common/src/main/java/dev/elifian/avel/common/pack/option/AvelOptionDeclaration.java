package dev.elifian.avel.common.pack.option;

import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;

record AvelOptionDeclaration(AvelOption option, boolean isCommentedOut, int declarationStart, int valueStart,
        int valueEnd) {
    private static final int NO_VALUE_POSITION = -1;

    static AvelOptionDeclaration toggle(AvelOption option, boolean isCommentedOut, int declarationStart) {
        return new AvelOptionDeclaration(option, isCommentedOut, declarationStart, NO_VALUE_POSITION,
                NO_VALUE_POSITION);
    }

    static AvelOptionDeclaration valued(AvelOption option, int declarationStart, int valueStart, int valueEnd) {
        return new AvelOptionDeclaration(option, false, declarationStart, valueStart, valueEnd);
    }
}
