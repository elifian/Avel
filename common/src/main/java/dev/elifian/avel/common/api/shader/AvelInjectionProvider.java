package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Set;

/**
 * Selects shader injections by program family. Providers run by priority, and changing the returned injection requires
 * AvelApi.reload() (or registering the provider again).
 */
@ChaosApi.Since("0.1.0")
public interface AvelInjectionProvider {
    /** Unique id used in diagnostics. */
    String id();

    /** Families whose programs this provider injects into; other families are never asked. */
    Set<AvelProgramFamily> families();

    /**
     * Returns the injection for programs of family, or null / AvelShaderInjection.none() for
     * nothing.
     *
     * @param isShadowPass whether the program is the shadow-pass program drawing that geometry
     */
    AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass);

    /** Ordering among providers; higher runs first. */
    default int priority() {
        return 0;
    }
}
