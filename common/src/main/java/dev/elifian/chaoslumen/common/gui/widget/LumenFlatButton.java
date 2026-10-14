package dev.elifian.chaoslumen.common.gui.widget;

import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.FOCUS;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.HEADER;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.HOVER;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.MUTED;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ROW;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TEXT;

import dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public final class LumenFlatButton extends AbstractButton {
    private static final int GLYPH_HEIGHT = 8;

    private final Runnable action;

    public LumenFlatButton(int x, int y, int width, int height, Component message, Runnable action) {
        super(x, y, width, height, message);
        this.action = action;
    }

    @Override
    public void onPress() {
        this.action.run();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = this.getX();
        int top = this.getY();
        int right = left + this.getWidth();
        int bottom = top + this.getHeight();
        graphics.fill(left, top, right, bottom, this.backgroundColor());
        Font font = Minecraft.getInstance().font;
        int textTop = top + (this.getHeight() - GLYPH_HEIGHT) / 2;
        graphics.drawCenteredString(font, this.getMessage(), left + this.getWidth() / 2, textTop, this.textColor());
        if (this.active && this.isFocused()) {
            LumenStyledScreen.renderBorder(graphics, left, top, right, bottom, LumenStyledScreen.color(FOCUS));
        }
    }

    private int backgroundColor() {
        if (!this.active) {
            return LumenStyledScreen.color(ROW);
        }
        return this.isHovered() ? LumenStyledScreen.color(HOVER) : LumenStyledScreen.color(HEADER);
    }

    private int textColor() {
        return this.active ? LumenStyledScreen.color(TEXT) : LumenStyledScreen.color(MUTED);
    }
}
