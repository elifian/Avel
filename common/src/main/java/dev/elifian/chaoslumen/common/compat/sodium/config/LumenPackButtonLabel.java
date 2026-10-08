package dev.elifian.chaoslumen.common.compat.sodium.config;

import dev.elifian.chaoslumen.common.gui.screen.LumenPackScreen;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

public final class LumenPackButtonLabel {
    private static final String ELLIPSIS = "...";
    private static final String OPEN_ARROW_AFTER_VALUE = " >";
    private static final int ROW_WIDTH_DIVISOR_FOR_LABEL = 2;

    private LumenPackButtonLabel() {
    }

    public static Component currentPackWithArrow(Font font, int rowWidth, int arrowColor) {
        Component arrow = Component.literal(OPEN_ARROW_AFTER_VALUE).withStyle(style -> style.withColor(arrowColor));
        return Component.literal(currentPackFittingHalfRow(font, rowWidth)).append(arrow);
    }

    public static String currentPackFittingHalfRow(Font font, int rowWidth) {
        String packLabel = LumenPackScreen.currentPackLabel().getString();
        int maxWidth = rowWidth / ROW_WIDTH_DIVISOR_FOR_LABEL;
        if (font.width(packLabel) <= maxWidth) {
            return packLabel;
        }
        return font.plainSubstrByWidth(packLabel, maxWidth - font.width(ELLIPSIS)) + ELLIPSIS;
    }
}
