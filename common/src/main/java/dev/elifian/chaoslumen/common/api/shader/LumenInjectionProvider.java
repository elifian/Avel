package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import java.util.Set;

/**
 * Chooses the {@link LumenShaderInjection} for every pack program of some {@link LumenProgramFamily program
 * families}, whichever renderer issued the draw: vanilla core shaders, Sodium/Embeddium chunk rendering, and other
 * mods' shaders routed through a {@link LumenProgramProvider}. Programs are selected by family only, never by shader
 * or program name, so an injection reaches the same geometry in every pack. Register it through
 * {@link LumenApi#registerInjectionProvider}, and the injection's {@link LumenShaderInjection#uniformProvider()}
 * through {@link LumenApi#registerUniformProvider}.
 *
 * <p>Providers are applied in descending {@link #priority()}, ties in registration order: the hooks of a
 * higher-priority provider run first and later ones see their result. Injections are collected once per pack load on
 * the render thread; call {@link LumenApi#reload()} after changing what {@link #injection} returns. Values that change
 * at runtime (strength, enable flags) belong in uniforms of the injection or {@link LumenSceneValue}s, so no program
 * has to be recompiled.</p>
 */
public interface LumenInjectionProvider {
    /** Unique id used in diagnostics. */
    String id();

    /** Families whose programs this provider injects into; other families are never asked. */
    Set<LumenProgramFamily> families();

    /**
     * Returns the injection for programs of {@code family}, or {@code null} / {@link LumenShaderInjection#none()} for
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
