package dev.elifian.chaoslumen.common.api.event;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Weather of the client level as the player sees it (rain and thunder levels after scene overrides), reported by
 * LumenListener.weatherChanged.
 */
@ChaosApi.Since("0.1.0")
public enum LumenWeather {
    CLEAR,
    /** Rain (or snow in cold biomes) is falling: the rain level is above vanilla's 0.2 threshold. */
    RAIN,
    /** A thunderstorm: raining with a thunder level above vanilla's 0.9 threshold. */
    THUNDER
}
