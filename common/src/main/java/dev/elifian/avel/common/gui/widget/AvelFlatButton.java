package dev.elifian.avel.common.gui.widget;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.FOCUS;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HOVER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ROW;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import dev.elifian.avel.common.gui.screen.AvelStyledScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public final class AvelFlatButton extends AbstractButton {
    private static final int GLYPH_HEIGHT = 8;

    private final Runnable action;

    public AvelFlatButton(int x, int y, int width, int height, Component message, Runnable action) {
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
            AvelStyledScreen.renderBorder(graphics, left, top, right, bottom, AvelStyledScreen.color(FOCUS));
        }
    }

    private int backgroundColor() {
        if (!this.active) {
            return AvelStyledScreen.color(ROW);
        }
        return this.isHovered() ? AvelStyledScreen.color(HOVER) : AvelStyledScreen.color(HEADER);
    }

    private int textColor() {
        return this.active ? AvelStyledScreen.color(TEXT) : AvelStyledScreen.color(MUTED);
    }
}
