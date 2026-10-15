package dev.elifian.chaoslumen.common.compat.chaoslib;

public final class LumenChaosLib {
    private static final String ENGINE_CLASS = "dev.elifian.chaoslib.common.engine.ChaosEngine";
    private static final boolean IS_PRESENT = isEnginePresent();

    private LumenChaosLib() {
    }

    public static boolean isPresent() {
        return IS_PRESENT;
    }

    private static boolean isEnginePresent() {
        try {
            Class.forName(ENGINE_CLASS, false, LumenChaosLib.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }
}
