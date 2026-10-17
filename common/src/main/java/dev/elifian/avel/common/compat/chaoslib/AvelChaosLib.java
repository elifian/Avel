package dev.elifian.avel.common.compat.chaoslib;

public final class AvelChaosLib {
    private static final String ENGINE_CLASS = "dev.elifian.chaoslib.common.engine.ChaosEngine";
    private static final boolean IS_PRESENT = isEnginePresent();

    private AvelChaosLib() {
    }

    public static boolean isPresent() {
        return IS_PRESENT;
    }

    private static boolean isEnginePresent() {
        try {
            Class.forName(ENGINE_CLASS, false, AvelChaosLib.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }
}
