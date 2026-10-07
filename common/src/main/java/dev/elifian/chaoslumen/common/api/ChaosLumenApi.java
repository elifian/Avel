package dev.elifian.chaoslumen.common.api;

import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;

/**
 * Entry point for mods integrating with ChaosLumen: {@code ChaosLumenApi.get()} returns the {@link LumenApi} that
 * controls packs, scene values, sky elements, programs and passes.
 */
public final class ChaosLumenApi {
    private ChaosLumenApi() {
    }

    /** The API instance; always non-null once the mod has initialised on the client. */
    public static LumenApi get() {
        return LumenRuntimeManager.get();
    }
}
