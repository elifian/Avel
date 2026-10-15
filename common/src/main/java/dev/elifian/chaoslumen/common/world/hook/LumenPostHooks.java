package dev.elifian.chaoslumen.common.world.hook;

public final class LumenPostHooks {
    private static boolean isEntityEffectAppliedByStack;

    private LumenPostHooks() {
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
