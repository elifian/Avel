package dev.elifian.avel.common.pack.program;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;

public final class AvelAddonPrograms {
    private static final String INVERSE_SUFFIX = "Inverse";
    private static final String DRAW_PROJECTION = "projectionMatrix";
    private static final String DRAW_PROJECTION_INVERSE = "projectionMatrixInverse";

    private static final Map<String, AvelProgramKind> BASE_KINDS = new ConcurrentHashMap<>();
    private static final Map<String, String> PROJECTION_UNIFORMS = new ConcurrentHashMap<>();
    private static final Map<String, String> MACROS = new ConcurrentHashMap<>();

    private AvelAddonPrograms() {
    }

    public static void register(String name, AvelProgramKind baseKind, @Nullable String projectionUniform) {
        BASE_KINDS.put(name, baseKind);
        if (projectionUniform == null) PROJECTION_UNIFORMS.remove(name);
        else PROJECTION_UNIFORMS.put(name, projectionUniform);
    }

    public static void defineMacro(String name, String value) {
        MACROS.put(name, value);
    }

    public static AvelProgramKind baseKind(String name) {
        return BASE_KINDS.get(name);
    }

    public static @Nullable String projectionUniform(String addonName) {
        return PROJECTION_UNIFORMS.get(addonName);
    }

    public static String drawProjectionMember(String addonName, String uniform) {
        String projection = PROJECTION_UNIFORMS.get(addonName);
        if (projection == null || !uniform.startsWith(projection)) return null;
        String suffix = uniform.substring(projection.length());
        return suffix.isEmpty() ? DRAW_PROJECTION : suffix.equals(INVERSE_SUFFIX) ? DRAW_PROJECTION_INVERSE : null;
    }

    public static Map<String, String> macros() {
        return MACROS;
    }
}
