package dev.elifian.chaoslumen.common.api.menu;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.gui.GuiGraphics;

/** Mod code drawing a menu layer. Runs on the render thread; an exception disables the layer for the session. */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface LumenMenuRenderer {
    void render(GuiGraphics graphics, LumenMenuContext context);
}
