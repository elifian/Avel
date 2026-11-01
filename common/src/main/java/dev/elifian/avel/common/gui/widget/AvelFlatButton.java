package dev.elifian.avel.common.gui.widget;

import dev.elifian.avel.common.gui.screen.AvelStyledScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.InputWithModifiers;
//#endif

public final class AvelFlatButton extends AbstractButton {
    private static final int GLYPH_HEIGHT = 8;
    private static final int TEXT_INSET = 4;

    private final Runnable action;

    public AvelFlatButton(int x, int y, int width, int height, Component message, Runnable action) {
        super(x, y, width, height, message);
        this.action = action;
    }

    @Override
//#if MC >= 26.3
    //$$ public void onPress(InputWithModifiers input) {
//#else
    public void onPress() {
//#endif
        this.action.run();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }

    @Override
//#if MC >= 26.3
    //$$ protected void extractContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        int left = this.getX();
        int top = this.getY();
        int right = left + this.getWidth();
        int bottom = top + this.getHeight();
        boolean isLit = this.active && this.isHoveredOrFocused();
        AvelStyledScreen.renderControl(graphics, left, top, right, bottom, isLit, false);
        Font font = Minecraft.getInstance().font;
        int textTop = top + (this.getHeight() - GLYPH_HEIGHT) / 2;
        FormattedCharSequence message = AvelStyledScreen.fitToWidth(font, this.getMessage(), this.getWidth() - 2 * TEXT_INSET);
        graphics.drawCenteredString(font, message, left + this.getWidth() / 2, textTop, AvelStyledScreen.controlLabelColor(this.active, isLit));
    }
}
