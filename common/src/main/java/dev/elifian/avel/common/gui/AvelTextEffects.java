package dev.elifian.avel.common.gui;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

public final class AvelTextEffects {
    private static final String SHAKE_MARKER = "avel:shake";
    private static final long SHAKE_FRAME_MILLIS = 60;
    private static final long SHAKE_FRAME_PRIME = 7919;
    private static final long SHAKE_GLYPH_PRIME = 0x9E3779B97F4A7C15L;
    private static final int SHAKE_X_SHIFT = 29;
    private static final int SHAKE_Y_SHIFT = 41;
    private static final int SHAKE_SPAN = 3;
    private static final int SHAKE_CENTER = 1;

    private AvelTextEffects() {
    }

    public static MutableComponent shaking(Component text) {
        return text.copy().withStyle(style -> style.withInsertion(SHAKE_MARKER));
    }

    public static boolean isShaking(Component text) {
        return SHAKE_MARKER.equals(text.getStyle().getInsertion());
    }

    public static void drawBold(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, true);
        float pixel = 1.0F / (float) Minecraft.getInstance().getWindow().getGuiScale();
//#if MC >= 26.3
        //$$ graphics.pose().pushMatrix();
        //$$ graphics.pose().translate(pixel, 0.0F);
//#else
        graphics.pose().pushPose();
        graphics.pose().translate(pixel, 0.0F, 0.0F);
//#endif
        graphics.drawString(font, text, x, y, color, false);
//#if MC >= 26.3
        //$$ graphics.pose().popMatrix();
//#else
        graphics.pose().popPose();
//#endif
    }

    public static void drawShaking(GuiGraphics graphics, Font font, Component text, int x, int y, int color, boolean isBold) {
        Style style = text.getStyle();
        String characters = text.getString();
        long frame = Util.getMillis() / SHAKE_FRAME_MILLIS;
        int glyphX = x;
        for (int i = 0; i < characters.length(); i++) {
            Component glyph = Component.literal(String.valueOf(characters.charAt(i))).withStyle(style);
            long seed = (frame * SHAKE_FRAME_PRIME + i) * SHAKE_GLYPH_PRIME;
            int dx = (int) Math.floorMod(seed >> SHAKE_X_SHIFT, SHAKE_SPAN) - SHAKE_CENTER;
            int dy = (int) Math.floorMod(seed >> SHAKE_Y_SHIFT, SHAKE_SPAN) - SHAKE_CENTER;
            if (isBold) drawBold(graphics, font, glyph.getVisualOrderText(), glyphX + dx, y + dy, color);
            else graphics.drawString(font, glyph, glyphX + dx, y + dy, color);
            glyphX += font.width(glyph);
        }
    }
}
