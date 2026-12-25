package dev.elifian.avel.common.runtime.post;

public final class AvelPostHooks {
    private static boolean isEntityEffectAppliedByStack;

    private AvelPostHooks() {
    }

    public static void markEntityEffectAppliedByStack() {
        isEntityEffectAppliedByStack = true;
    }

    public static boolean shouldVanillaApplyEntityEffect() {
        boolean wasAppliedByStack = isEntityEffectAppliedByStack;
        isEntityEffectAppliedByStack = false;
        return !wasAppliedByStack;
    }
}
