package dev.elifian.chaoslumen.common.gui.screen;

import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ACCENT;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

final class LumenOptionHighlight {
    private static final long FADE_DURATION_MILLIS = 2500L;
    private static final int START_ALPHA = 0x80;
    private static final int ALPHA_SHIFT = 24;
    private static final int RGB_MASK = 0xFFFFFF;

    private String highlightedOptionName;
    private long startMillis;

    void start(String optionName) {
        this.highlightedOptionName = optionName;
        this.startMillis = Util.getMillis();
    }

    void render(GuiGraphics graphics, String optionName, int x, int y, int width, int height) {
        if (this.highlightedOptionName == null || !this.highlightedOptionName.equals(optionName)) {
            return;
        }
        long ageMillis = Util.getMillis() - this.startMillis;
        if (ageMillis >= FADE_DURATION_MILLIS) {
            this.highlightedOptionName = null;
            return;
        }
        graphics.fill(x, y, x + width, y + height, fadedThemeColor(ageMillis));
    }

    private static int fadedThemeColor(long ageMillis) {
        double remainingFraction = 1.0 - (double) ageMillis / FADE_DURATION_MILLIS;
        int alpha = (int) (START_ALPHA * remainingFraction);
        return alpha << ALPHA_SHIFT | LumenStyledScreen.color(ACCENT) & RGB_MASK;
    }
}
