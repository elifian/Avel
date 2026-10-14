package dev.elifian.chaoslumen.common.gui;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class LumenTextEffects {
    private static final String SHAKE_MARKER = "chaoslumen:shake";
    private static final long SHAKE_FRAME_MILLIS = 60;
    private static final long SHAKE_FRAME_PRIME = 7919;
    private static final long SHAKE_GLYPH_PRIME = 0x9E3779B97F4A7C15L;
    private static final int SHAKE_X_SHIFT = 29;
    private static final int SHAKE_Y_SHIFT = 41;
    private static final int SHAKE_SPAN = 3;
    private static final int SHAKE_CENTER = 1;

    private LumenTextEffects() {
    }

    public static MutableComponent shaking(Component text) {
        return text.copy().withStyle(style -> style.withInsertion(SHAKE_MARKER));
    }

    public static boolean isShaking(Component text) {
        return SHAKE_MARKER.equals(text.getStyle().getInsertion());
    }

    public static void drawShaking(GuiGraphics graphics, Font font, Component text, int x, int y, int color) {
        Style style = text.getStyle();
        String characters = text.getString();
        long frame = Util.getMillis() / SHAKE_FRAME_MILLIS;
        int glyphX = x;
        for (int i = 0; i < characters.length(); i++) {
            Component glyph = Component.literal(String.valueOf(characters.charAt(i))).withStyle(style);
            long seed = (frame * SHAKE_FRAME_PRIME + i) * SHAKE_GLYPH_PRIME;
            int dx = (int) Math.floorMod(seed >> SHAKE_X_SHIFT, SHAKE_SPAN) - SHAKE_CENTER;
            int dy = (int) Math.floorMod(seed >> SHAKE_Y_SHIFT, SHAKE_SPAN) - SHAKE_CENTER;
            graphics.drawString(font, glyph, glyphX + dx, y + dy, color);
            glyphX += font.width(glyph);
        }
    }
}
