package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.color;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.MARGIN;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.RGB_MASK;

import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.gui.menu.AvelMenuPainter;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Pack menu style and world preview of an Avel screen. {@link AvelStyledScreen} and {@link AvelSettingsScreen} extend different
 * ChaosLib bases, so both forward their frame and input hooks here.
 */
final class AvelScreenMenu {
    private static final Component PREVIEW_HINT = Component.translatable("avel.screen.preview.hint");
    private static final float PREVIEW_PANEL_OPACITY = 0.5f;
    private static final int ALPHA_SHIFT = 24;

    private final UnaryOperator<String> optionValues;
    private boolean isPreviewing;

    AvelScreenMenu(UnaryOperator<String> optionValues) {
        this.optionValues = optionValues;
    }

    /** Applies the menu style of {@code screen}; false while previewing, when only the hint is drawn. */
    boolean beginFrame(GuiGraphics graphics, Font font, AvelMenuScreen screen, String page) {
        AvelMenuPainter.get().begin(screen, page, this.optionValues);
        if (!this.isPreviewing) return true;
        graphics.drawCenteredString(font, PREVIEW_HINT, graphics.guiWidth() / 2, graphics.guiHeight() - MARGIN - font.lineHeight, color(MUTED));
        return false;
    }

    void endFrame(GuiGraphics graphics, int mouseX, int mouseY, boolean showsWorld, int panelRight) {
        AvelMenuPainter painter = AvelMenuPainter.get();
        if (!showsWorld) painter.paint(graphics, AvelMenuLayer.Placement.OVERLAY, mouseX, mouseY);
        else if (panelRight > 0) painter.paint(graphics, AvelMenuLayer.Placement.OVERLAY, mouseX, mouseY, panelRight, PREVIEW_PANEL_OPACITY);
    }

    /** {@code vanillaBackground} draws the screen's own background; it is skipped while the world shows. */
    void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, boolean showsWorld, int panelRight, Runnable vanillaBackground) {
        AvelMenuPainter painter = AvelMenuPainter.get();
        if (!showsWorld) {
            vanillaBackground.run();
            painter.paint(graphics, AvelMenuLayer.Placement.BACKGROUND, mouseX, mouseY);
            return;
        }
        if (panelRight <= 0) return;
        int header = color(HEADER);
        int alpha = Math.round((header >>> ALPHA_SHIFT) * PREVIEW_PANEL_OPACITY);
        graphics.fill(0, 0, panelRight, graphics.guiHeight(), alpha << ALPHA_SHIFT | header & RGB_MASK);
        painter.paint(graphics, AvelMenuLayer.Placement.BACKGROUND, mouseX, mouseY, panelRight, PREVIEW_PANEL_OPACITY);
    }

    void startPreview() {
        this.isPreviewing = true;
    }

    boolean isPreviewing() {
        return this.isPreviewing;
    }

    /** Any key or click ends the preview and is consumed by it. */
    boolean stopPreview() {
        if (!this.isPreviewing) return false;
        this.isPreviewing = false;
        return true;
    }
}
