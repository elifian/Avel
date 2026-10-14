package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * What a custom layer draws over, in GUI coordinates.
 *
 * @param screen  screen being drawn
 * @param page    open option page on LumenMenuScreen.OPTIONS ("main" or a screen name of the pack), null elsewhere
 * @param seconds time since the menu style system started, for animation
 * @param opacity layer opacity times the fade weight of its style, 0..1
 */
@ChaosApi.Since("0.1.0")
public record LumenMenuContext(LumenMenuScreen screen, String page, int width, int height, int mouseX, int mouseY,
        float seconds, float opacity) {
}
