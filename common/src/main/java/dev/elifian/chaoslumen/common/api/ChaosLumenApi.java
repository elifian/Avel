package dev.elifian.chaoslumen.common.api;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;

@ChaosApi.Since("0.1.0")
public final class ChaosLumenApi {
    private static final int API_VERSION = 1;

    private ChaosLumenApi() {
    }

    /** The API instance; always non-null once the mod has initialised on the client. */
    public static LumenApi get() {
        return LumenRuntimeManager.get();
    }

    /**
     * API version of the installed ChaosLumen, one higher for every release that adds methods or types. Skip features
     * the installed version predates instead of failing with NoSuchMethodError; docs/api/README.md lists them.
     */
    public static int apiVersion() {
        return API_VERSION;
    }
}
