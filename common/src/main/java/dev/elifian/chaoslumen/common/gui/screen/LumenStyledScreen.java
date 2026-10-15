package dev.elifian.chaoslumen.common.gui.screen;

import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ACCENT;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ACCENT_LIGHT;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.HEADER;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.HOVER;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.MUTED;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ROW;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.SCROLL_THUMB;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.SCROLL_TRACK;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TEXT;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TITLE;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TOOLTIP;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuColor;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuLayer;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuScreen;
import dev.elifian.chaoslumen.common.gui.LumenTextEffects;
import dev.elifian.chaoslumen.common.gui.menu.LumenMenuPainter;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public abstract class LumenStyledScreen extends Screen {
    static final int MARGIN = 5;
    static final int ROW_HEIGHT = 18;
    static final int DETAIL_LINE_HEIGHT = 11;
    static final int GROUP_GAP = 3;
    static final int SECTION_GAP = 6;
    static final int ROW_INSET = 3;
    static final int BUTTON_WIDTH = 65;
    static final int BUTTON_HEIGHT = 20;
    static final int SCROLLBAR_WIDTH = 7;
    static final int SCROLLBAR_SPACE = MARGIN + SCROLLBAR_WIDTH;
    static final int SCROLL_STEP = ROW_HEIGHT * 2;
    static final int TICK_BOX_CONTROL_WIDTH = 30;
    static final int SLIDER_WIDTH = 90;
    private static final int MARGINS_AROUND_BUTTON_ROW = 3;
    private static final int TEXT_PADDING = 6;
    private static final int TEXT_TOP = 5;
    private static final int DETAIL_TEXT_TOP = 3;
    private static final int LABEL_END_PADDING = 20;
    private static final int TICK_BOX_SIZE = 10;
    private static final int TICK_BOX_CHECK_INSET = 2;
    private static final int TICK_BOX_CORNER_LENGTH = 3;
    private static final int LINE_THICKNESS = 1;
    private static final int SLIDER_HEIGHT = 10;
    private static final int SLIDER_THUMB_WIDTH = 4;
    private static final int TOOLTIP_PADDING = 4;
    private static final int TOOLTIP_LINE_HEIGHT = 11;
    private static final int TOOLTIP_PARAGRAPH_GAP = 8;
    private static final float TOOLTIP_Z_OFFSET = 400.0F;
    private static final float CLICK_SOUND_PITCH = 1.0F;

    static final Component PATH_SEPARATOR = Component.literal(" \u203A ");
    private static final Component ELLIPSIS = Component.literal("...");
    private static final Component SECTION_MARK = Component.literal("\u25C6 ");
    private static final Component PREVIEW_HINT = Component.translatable("chaoslumen.screen.preview.hint");

    final Screen parent;
    private final UnaryOperator<String> menuOptionValues = this::menuOptionValue;
    private boolean shouldCloseOnEscapeRelease;
    private boolean isPreviewing;

    LumenStyledScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        LumenMenuPainter painter = LumenMenuPainter.get();
        painter.begin(this.menuScreen(), this.menuPage(), this.menuOptionValues);
        if (this.isPreviewing) {
            graphics.drawCenteredString(this.font, PREVIEW_HINT, this.width / 2,
                    this.height - MARGIN - this.font.lineHeight, color(MUTED));
            return;
        }
//#if MC < 1.21.1
        //$$ if (!this.showsWorld()) {
            //$$ this.renderBackground(graphics);
            //$$ painter.paint(graphics, LumenMenuLayer.Placement.BACKGROUND, mouseX, mouseY);
        //$$ }
//#endif
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderContents(graphics, mouseX, mouseY, partialTick);
        if (!this.showsWorld()) {
            painter.paint(graphics, LumenMenuLayer.Placement.OVERLAY, mouseX, mouseY);
        }
    }

//#if MC >= 1.21.1
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.showsWorld()) {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
            LumenMenuPainter.get().paint(graphics, LumenMenuLayer.Placement.BACKGROUND, mouseX, mouseY);
        }
    }
//#endif

    abstract LumenMenuScreen menuScreen();

    String menuPage() {
        return null;
    }

    String menuOptionValue(String name) {
        return null;
    }

    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    public static int color(LumenMenuColor color) {
        return LumenMenuPainter.get().color(color);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.isPreviewing) {
            this.isPreviewing = false;
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.shouldCloseOnEscapeRelease = true;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE && this.shouldCloseOnEscapeRelease) {
            this.shouldCloseOnEscapeRelease = false;
            this.onClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.isPreviewing) {
            this.isPreviewing = false;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    void startPreview() {
        this.isPreviewing = true;
    }

    boolean isPreviewing() {
        return this.isPreviewing;
    }

    boolean showsWorld() {
        return this.isPreviewing;
    }

    boolean canPreview() {
        return this.minecraft.level != null;
    }

    int listBottom() {
        return this.height - BUTTON_HEIGHT - MARGINS_AROUND_BUTTON_ROW * MARGIN;
    }

    int buttonTop() {
        return this.height - MARGIN - BUTTON_HEIGHT;
    }

    static Component titleHeaderText(Component title) {
        return title.copy().withStyle(ChatFormatting.BOLD);
    }

    static Component sectionHeaderText(Component title) {
        return SECTION_MARK.copy().append(title);
    }

    static void renderRowBackground(GuiGraphics graphics, int x, int y, int width, int height, boolean isHovered) {
        graphics.fill(x, y, x + width, y + height, isHovered ? color(HOVER) : color(ROW));
    }

    static void renderRowMarker(GuiGraphics graphics, int rowLeft, int y, int height) {
        graphics.fill(rowLeft - ROW_INSET, y, rowLeft - LINE_THICKNESS, y + height, color(ACCENT));
    }

    void renderTitleHeader(GuiGraphics graphics, int x, int y, int width, Component title, Component detail) {
        graphics.fill(x, y, x + width, y + ROW_HEIGHT, color(TITLE));
        int detailWidth = detail == null ? 0
                : this.renderValue(graphics, x + width, y, detail, width / 2, color(MUTED));
        this.renderLabel(graphics, x, y, width, title, color(ACCENT_LIGHT), detailWidth);
    }

    void renderSectionHeader(GuiGraphics graphics, int x, int y, int width, Component title, boolean isHovered) {
        graphics.fill(x, y, x + width, y + ROW_HEIGHT, isHovered ? color(HOVER) : color(HEADER));
        this.renderLabel(graphics, x, y, width, title, isHovered ? color(ACCENT_LIGHT) : color(ACCENT), 0);
    }

    void renderLabel(GuiGraphics graphics, int x, int y, int width, Component label, int color, int controlWidth) {
        FormattedCharSequence text = this.fitToWidth(label, width - controlWidth - LABEL_END_PADDING);
        graphics.drawString(this.font, text, x + TEXT_PADDING, y + TEXT_TOP, color);
    }

    int renderValue(GuiGraphics graphics, int right, int y, Component value, int maxWidth, int color) {
        if (LumenTextEffects.isShaking(value)) {
            int shakingWidth = this.font.width(value);
            LumenTextEffects.drawShaking(graphics, this.font, value, right - TEXT_PADDING - shakingWidth,
                    y + TEXT_TOP, color);
            return TEXT_PADDING + shakingWidth;
        }
        FormattedCharSequence text = this.fitToWidth(value, maxWidth);
        int textWidth = this.font.width(text);
        graphics.drawString(this.font, text, right - TEXT_PADDING - textWidth, y + TEXT_TOP, color);
        return TEXT_PADDING + textWidth;
    }

    void renderDetailLine(GuiGraphics graphics, int x, int y, int width, Component text) {
        graphics.drawString(this.font, this.fitToWidth(text, width - 2 * TEXT_PADDING), x + TEXT_PADDING,
                y + DETAIL_TEXT_TOP, color(MUTED));
    }

    static int renderTickBox(GuiGraphics graphics, int right, int y, boolean isChecked, boolean isEnabled) {
        int left = right - TEXT_PADDING - TICK_BOX_SIZE;
        int top = y + (ROW_HEIGHT - TICK_BOX_SIZE) / 2;
        int boxRight = left + TICK_BOX_SIZE;
        int boxBottom = top + TICK_BOX_SIZE;
        int color = tickBoxColor(isChecked, isEnabled);
        if (isChecked) {
            graphics.fill(left + TICK_BOX_CHECK_INSET, top + TICK_BOX_CHECK_INSET, boxRight - TICK_BOX_CHECK_INSET,
                    boxBottom - TICK_BOX_CHECK_INSET, color);
        }
        if (isEnabled) {
            renderBorder(graphics, left, top, boxRight, boxBottom, color);
        } else {
            renderCorners(graphics, left, top, boxRight, boxBottom, color);
        }
        return left;
    }

    private static int tickBoxColor(boolean isChecked, boolean isEnabled) {
        if (!isEnabled) {
            return color(MUTED);
        }
        return isChecked ? color(ACCENT) : color(TEXT);
    }

    public static void renderBorder(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        graphics.fill(left, top, right, top + LINE_THICKNESS, color);
        graphics.fill(left, bottom - LINE_THICKNESS, right, bottom, color);
        graphics.fill(left, top + LINE_THICKNESS, left + LINE_THICKNESS, bottom - LINE_THICKNESS, color);
        graphics.fill(right - LINE_THICKNESS, top + LINE_THICKNESS, right, bottom - LINE_THICKNESS, color);
    }

    private static void renderCorners(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        int corner = TICK_BOX_CORNER_LENGTH;
        int line = LINE_THICKNESS;
        graphics.fill(left, top, left + corner, top + line, color);
        graphics.fill(left, top, left + line, top + corner, color);
        graphics.fill(right - corner, top, right, top + line, color);
        graphics.fill(right - line, top, right, top + corner, color);
        graphics.fill(left, bottom - line, left + corner, bottom, color);
        graphics.fill(left, bottom - corner, left + line, bottom, color);
        graphics.fill(right - corner, bottom - line, right, bottom, color);
        graphics.fill(right - line, bottom - corner, right, bottom, color);
    }

    int renderSlider(GuiGraphics graphics, int right, int y, Component value, int maxWidth, double position,
            boolean isActive) {
        int sliderControlWidth = TEXT_PADDING + SLIDER_WIDTH;
        if (!isActive) {
            return this.renderValue(graphics, right, y, value, maxWidth, color(TEXT)) + sliderControlWidth;
        }
        int sliderLeft = sliderLeft(right);
        int top = y + (ROW_HEIGHT - SLIDER_HEIGHT) / 2;
        int trackY = top + (SLIDER_HEIGHT - LINE_THICKNESS) / 2;
        graphics.fill(sliderLeft, trackY, sliderLeft + SLIDER_WIDTH, trackY + LINE_THICKNESS, color(ACCENT_LIGHT));
        int thumbLeft = sliderLeft + (int) (position * SLIDER_WIDTH) - SLIDER_THUMB_WIDTH / 2;
        graphics.fill(thumbLeft, top, thumbLeft + SLIDER_THUMB_WIDTH, top + SLIDER_HEIGHT, color(TEXT));
        return this.renderValue(graphics, sliderLeft, y, value, maxWidth, color(TEXT)) + sliderControlWidth;
    }

    static double sliderPosition(double mouseX, int right) {
        return Mth.clamp((mouseX - sliderLeft(right)) / SLIDER_WIDTH, 0.0, 1.0);
    }

    static boolean isOverSlider(double mouseX, int right) {
        int sliderLeft = sliderLeft(right);
        return mouseX >= sliderLeft - SLIDER_THUMB_WIDTH && mouseX <= sliderLeft + SLIDER_WIDTH + SLIDER_THUMB_WIDTH;
    }

    private static int sliderLeft(int right) {
        return right - TEXT_PADDING - SLIDER_WIDTH;
    }

    static void renderScrollbar(GuiGraphics graphics, int x, int top, int bottom, double scroll, int contentHeight) {
        int visibleHeight = bottom - top;
        if (contentHeight <= visibleHeight) {
            return;
        }
        int thumbHeight = Math.max(ROW_HEIGHT, visibleHeight * visibleHeight / contentHeight);
        double scrolledFraction = scroll / (contentHeight - visibleHeight);
        int thumbTop = top + (int) ((visibleHeight - thumbHeight) * scrolledFraction);
        graphics.fill(x, top, x + SCROLLBAR_WIDTH, bottom, color(SCROLL_TRACK));
        graphics.fill(x, thumbTop, x + SCROLLBAR_WIDTH, thumbTop + thumbHeight, color(SCROLL_THUMB));
    }

    void renderTooltip(GuiGraphics graphics, int rowX, int rowY, int rowWidth, int rowHeight, int listTop,
            int listBottom, Component description, Component footer) {
        int boxLeft = rowX + ROW_INSET;
        int boxWidth = rowWidth - 2 * ROW_INSET;
        int textWidth = boxWidth - 2 * TOOLTIP_PADDING;
        List<FormattedCharSequence> descriptionLines = this.splitLines(description, textWidth);
        List<FormattedCharSequence> footerLines = this.splitLines(footer, textWidth);
        boolean hasBothParagraphs = !descriptionLines.isEmpty() && !footerLines.isEmpty();
        int paragraphGap = hasBothParagraphs ? TOOLTIP_PARAGRAPH_GAP - this.lastLineSpacing() : 0;
        int lineCount = descriptionLines.size() + footerLines.size();
        int boxHeight = 2 * TOOLTIP_PADDING + lineCount * TOOLTIP_LINE_HEIGHT - this.lastLineSpacing() + paragraphGap;
        int boxTop = tooltipTop(rowY, rowHeight, listTop, listBottom, boxHeight);
        int boxBottom = Math.min(listBottom, boxTop + boxHeight);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, TOOLTIP_Z_OFFSET);
        graphics.enableScissor(boxLeft, boxTop, boxLeft + boxWidth, boxBottom);
        graphics.fill(boxLeft, boxTop, boxLeft + boxWidth, boxBottom, color(TOOLTIP));
        int textLeft = boxLeft + TOOLTIP_PADDING;
        int textY = this.renderLines(graphics, descriptionLines, textLeft, boxTop + TOOLTIP_PADDING, color(TEXT));
        this.renderLines(graphics, footerLines, textLeft, textY + paragraphGap, color(MUTED));
        graphics.disableScissor();
        graphics.pose().popPose();
    }

    private List<FormattedCharSequence> splitLines(Component text, int width) {
        return text == null ? List.of() : this.font.split(text, width);
    }

    private int lastLineSpacing() {
        return TOOLTIP_LINE_HEIGHT - this.font.lineHeight;
    }

    private static int tooltipTop(int rowY, int rowHeight, int listTop, int listBottom, int boxHeight) {
        int belowRow = rowY + rowHeight + ROW_INSET;
        int roomBelow = listBottom - belowRow;
        int roomAbove = rowY - ROW_INSET - listTop;
        boolean fitsBelow = boxHeight <= roomBelow || roomBelow >= roomAbove;
        return fitsBelow ? belowRow : Math.max(listTop, rowY - ROW_INSET - boxHeight);
    }

    private int renderLines(GuiGraphics graphics, List<FormattedCharSequence> lines, int x, int y, int color) {
        int lineY = y;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(this.font, line, x, lineY, color);
            lineY += TOOLTIP_LINE_HEIGHT;
        }
        return lineY;
    }

    FormattedCharSequence fitToWidth(Component text, int width) {
        if (this.font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        FormattedText head = this.font.substrByWidth(text, Math.max(0, width - this.font.width(ELLIPSIS)));
        return Language.getInstance().getVisualOrder(FormattedText.composite(head, ELLIPSIS));
    }

    void playClickSound() {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,
                CLICK_SOUND_PITCH));
    }
}
