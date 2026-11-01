package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;

import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import net.minecraft.client.gui.GuiGraphics;

final class AvelOptionHighlight {
    private static final long FADE_DURATION_MILLIS = 2500L;
    private static final int START_ALPHA = 0x80;
    private static final int ALPHA_SHIFT = 24;
    private static final int RGB_MASK = 0xFFFFFF;

    private String highlightedOptionName;
    private long startMillis;

    void start(String optionName) {
        this.highlightedOptionName = optionName;
        this.startMillis = ChaosClock.millis();
    }

    void render(GuiGraphics graphics, String optionName, int x, int y, int width, int height) {
        if (this.highlightedOptionName == null || !this.highlightedOptionName.equals(optionName)) return;
        long ageMillis = ChaosClock.millis() - this.startMillis;
        if (ageMillis >= FADE_DURATION_MILLIS) {
            this.highlightedOptionName = null;
            return;
        }
        graphics.fill(x, y, x + width, y + height, fadedThemeColor(ageMillis));
    }

    private static int fadedThemeColor(long ageMillis) {
        double remainingFraction = 1.0 - (double) ageMillis / FADE_DURATION_MILLIS;
        int alpha = (int) (START_ALPHA * remainingFraction);
        return alpha << ALPHA_SHIFT | AvelStyledScreen.color(ACCENT) & RGB_MASK;
    }
}
