package dev.elifian.chaoslumen.common.api.shader;

import java.util.Set;

/**
 * Selects shader injections by program family. Providers run by priority, and changing the returned injection requires
 * a pack reload.
 */
public interface LumenInjectionProvider {
    /** Unique id used in diagnostics. */
    String id();

    /** Families whose programs this provider injects into; other families are never asked. */
    Set<LumenProgramFamily> families();

    /**
     * Returns the injection for programs of family, or null / LumenShaderInjection.none() for
     * nothing.
     *
     * @param isShadowPass whether the program is the shadow-pass program drawing that geometry
     */
    LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass);

    /** Ordering among providers; higher runs first. */
    default int priority() {
        return 0;
    }
}
