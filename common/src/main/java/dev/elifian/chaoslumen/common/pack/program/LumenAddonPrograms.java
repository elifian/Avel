package dev.elifian.chaoslumen.common.pack.program;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LumenAddonPrograms {
    private static final Map<String, LumenProgramKind> BASE_KINDS = new ConcurrentHashMap<>();
    private static final Map<String, String> MACROS = new ConcurrentHashMap<>();

    private LumenAddonPrograms() {
    }

    public static void register(String name, LumenProgramKind baseKind) {
        BASE_KINDS.put(name, baseKind);
    }

    public static void defineMacro(String name, String value) {
        MACROS.put(name, value);
    }

    public static LumenProgramKind baseKind(String name) {
        return BASE_KINDS.get(name);
    }

    public static Map<String, String> macros() {
        return MACROS;
    }
}
