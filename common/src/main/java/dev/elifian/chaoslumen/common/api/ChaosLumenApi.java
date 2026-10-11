package dev.elifian.chaoslumen.common.api;

import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;

public final class ChaosLumenApi {
    private ChaosLumenApi() {
    }

    /** The API instance; always non-null once the mod has initialised on the client. */
    public static LumenApi get() {
        return LumenRuntimeManager.get();
    }
}
