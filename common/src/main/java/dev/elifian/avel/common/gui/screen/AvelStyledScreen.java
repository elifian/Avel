package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_LIGHT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HOVER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ROW;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_THUMB;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_TRACK;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TITLE;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TOOLTIP;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.gui.AvelKeys;
import dev.elifian.avel.common.gui.AvelTextEffects;
import dev.elifian.avel.common.gui.menu.AvelMenuPainter;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

public abstract class AvelStyledScreen extends Screen {
    static final int MARGIN = 5;
    static final int ROW_HEIGHT = 16;
    static final int DETAIL_LINE_HEIGHT = 11;
    static final int GROUP_GAP = 3;
    static final int SECTION_GAP = 6;
    static final int ROW_INSET = 3;
    static final int BUTTON_WIDTH = 65;
    static final int BUTTON_HEIGHT = 20;
    static final int SCROLLBAR_WIDTH = 4;
    static final int SCROLLBAR_SPACE = MARGIN + SCROLLBAR_WIDTH;
    static final int SCROLL_STEP = ROW_HEIGHT * 2;
    static final int TICK_BOX_CONTROL_WIDTH = 30;
    static final int TICK_BOX_TRIM = 14;
    static final int SLIDER_WIDTH = 90;
    static final int NO_SLIDER_TRIM = 0;
    private static final int SCROLLBAR_HIT_SLOP = 3;
    private static final int MARGINS_AROUND_BUTTON_ROW = 3;
    private static final Component LINK_SUFFIX = Component.literal(" >");
    private static final int TEXT_PADDING = 6;
    private static final int TEXT_TOP = 4;
    private static final int DETAIL_TEXT_TOP = 3;
    private static final int LABEL_END_PADDING = 20;
    private static final int TICK_BOX_SIZE = 8;
    private static final int TICK_BOX_CHECK_INSET = 2;
    private static final int TICK_BOX_CORNER_LENGTH = 2;
    private static final int TICK_BOX_HIT_SLOP = 2;
    private static final int LINE_THICKNESS = 1;
    private static final int SLIDER_HEIGHT = 10;
    private static final int SLIDER_TRACK_HEIGHT = 4;
    private static final int SLIDER_THUMB_WIDTH = 3;
    private static final int CONTROL = 0xEE101010;
    private static final int CONTROL_LIT = 0xEE2A2A2A;
    private static final int CONTROL_BORDER = 0x66555555;
    private static final int CONTROL_BORDER_LIT = 0x99A0A0A0;
    private static final int CONTROL_BORDER_SELECTED = 0xFFE6E6E6;
    private static final int CONTROL_LABEL = 0xFFE6E6E6;
    private static final int CONTROL_LABEL_LIT = 0xFFFFFFFF;
    private static final int CONTROL_LABEL_DISABLED = 0xFF8A8A8A;
    private static final int TOOLTIP_PADDING = 4;
    private static final int TOOLTIP_LINE_HEIGHT = 11;
    private static final int TOOLTIP_PARAGRAPH_GAP = 8;
    private static final int TOOLTIP_MAX_WIDTH = 300;
//#if MC < 26.3
    private static final float TOOLTIP_Z_OFFSET = 400.0F;
//#endif
    private static final float CLICK_SOUND_PITCH = 1.0F;

    static final Component PATH_SEPARATOR = Component.literal(" \u203A ");
    private static final Component ELLIPSIS = Component.literal("...");
    private static final int SECTION_MARK_WIDTH = 4;
    private static final int SECTION_MARK_GAP = 4;
    private static final Component PREVIEW_HINT = Component.translatable("avel.screen.preview.hint");
    private static final float PREVIEW_PANEL_OPACITY = 0.5f;
    private static final int ALPHA_SHIFT = 24;
    private static final int RGB_MASK = 0x00FFFFFF;

    final Screen parent;
    private final UnaryOperator<String> menuOptionValues = this::menuOptionValue;
    private boolean shouldCloseOnEscapeRelease;
    private boolean isPreviewing;
    private DoubleConsumer scrollbarDrag;

    AvelStyledScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    @Override
//#if MC >= 26.3
    //$$ public final void extractRenderState(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        AvelMenuPainter painter = AvelMenuPainter.get();
        painter.begin(this.menuScreen(), this.menuPage(), this.menuOptionValues);
        if (this.isPreviewing) {
            graphics.drawCenteredString(this.font, PREVIEW_HINT, this.width / 2, this.height - MARGIN - this.font.lineHeight, color(MUTED));
            return;
        }
//#if MC < 1.21.1
        //$$ this.renderLegacyBackground(graphics, painter, mouseX, mouseY);
//#endif
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderContents(graphics, mouseX, mouseY, partialTick);
        if (!this.showsWorld()) {
            painter.paint(graphics, AvelMenuLayer.Placement.OVERLAY, mouseX, mouseY);
        } else if (this.panelRight() > 0) {
            painter.paint(graphics, AvelMenuLayer.Placement.OVERLAY, mouseX, mouseY, this.panelRight(), PREVIEW_PANEL_OPACITY);
        }
    }

    private void renderPanelBackground(GuiGraphics graphics, int mouseX, int mouseY) {
        int right = this.panelRight();
        if (right <= 0) return;
        int header = color(HEADER);
        int alpha = Math.round((header >>> ALPHA_SHIFT) * PREVIEW_PANEL_OPACITY);
        graphics.fill(0, 0, right, this.height, alpha << ALPHA_SHIFT | header & RGB_MASK);
        AvelMenuPainter.get().paint(graphics, AvelMenuLayer.Placement.BACKGROUND, mouseX, mouseY, right, PREVIEW_PANEL_OPACITY);
    }

    abstract AvelMenuScreen menuScreen();

    String menuPage() {
        return null;
    }

    String menuOptionValue(String name) {
        return null;
    }

    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    public static int color(AvelMenuColor color) {
        return AvelMenuPainter.get().color(color);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyPressed(KeyEvent event) {
//#else
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
//#endif
        if (this.isPreviewing) {
            this.isPreviewing = false;
            return true;
        }
        if (this.canPreview() && !(this.getFocused() instanceof EditBox) && AvelKeys.PREVIEW.matches(keyCode, scanCode)) {
            this.togglePreview();
            return true;
        }
//#if MC >= 26.3
        //$$ if (event.key() == InputConstants.KEY_ESCAPE) {
//#else
        if (keyCode == InputConstants.KEY_ESCAPE) {
//#endif
            this.shouldCloseOnEscapeRelease = true;
            return true;
        }
//#if MC >= 26.3
        //$$ return super.keyPressed(event);
//#else
        return super.keyPressed(keyCode, scanCode, modifiers);
//#endif
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyReleased(KeyEvent event) {
        //$$ int keyCode = event.key();
//#else
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
//#endif
        if (keyCode == InputConstants.KEY_ESCAPE && this.shouldCloseOnEscapeRelease) {
            this.shouldCloseOnEscapeRelease = false;
            this.onClose();
            return true;
        }
//#if MC >= 26.3
        //$$ return super.keyReleased(event);
//#else
        return super.keyReleased(keyCode, scanCode, modifiers);
//#endif
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
//#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
//#endif
        if (this.isPreviewing) {
            this.isPreviewing = false;
            return true;
        }
//#if MC >= 26.3
        //$$ return super.mouseClicked(mouseX, mouseY, button);
//#else
        return super.mouseClicked(mouseX, mouseY, button);
//#endif
    }

    boolean startScrollbarDrag(double mouseY, DoubleConsumer scrollToMouseY) {
        this.scrollbarDrag = scrollToMouseY;
        scrollToMouseY.accept(mouseY);
        return true;
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        //$$ double mouseY = event.y();
//#else
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
//#endif
        if (this.scrollbarDrag != null) {
            this.scrollbarDrag.accept(mouseY);
            return true;
        }
//#if MC >= 26.3
        //$$ return super.mouseDragged(event, dragX, dragY);
//#else
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
//#endif
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseReleased(MouseButtonEvent event) {
//#else
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
//#endif
        this.scrollbarDrag = null;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    void startPreview() {
        this.isPreviewing = true;
    }

    void togglePreview() {
        this.startPreview();
    }

    static Component withPreviewKey(Component label) {
        if (AvelKeys.PREVIEW.isUnbound()) return label;
        return Component.translatable("avel.screen.key_hint", label, keyLabel(AvelKeys.PREVIEW));
    }

    public static Component keyLabel(KeyMapping key) {
        String keyName = key.saveString();
        if (Language.getInstance().has(keyName)) return Component.translatable(keyName);
        return Component.literal(keyName.substring(keyName.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT));
    }

    boolean isPreviewing() {
        return this.isPreviewing;
    }

    boolean showsWorld() {
        return this.isPreviewing;
    }

    int panelRight() {
        return 0;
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

    static void renderRowBackground(GuiGraphics graphics, int x, int y, int width, int height, boolean isHovered) {
        graphics.fill(x, y, x + width, y + height, isHovered ? color(HOVER) : color(ROW));
    }

    static void renderRowMarker(GuiGraphics graphics, int rowLeft, int y, int height) {
        graphics.fill(rowLeft - ROW_INSET, y, rowLeft - LINE_THICKNESS, y + height, color(ACCENT));
    }

    void renderTitleHeader(GuiGraphics graphics, int x, int y, int width, Component title, Component detail) {
        graphics.fill(x, y, x + width, y + ROW_HEIGHT, color(TITLE));
        int detailWidth = detail == null ? 0 : this.renderValue(graphics, x + width, y, detail, width / 2, color(MUTED));
        FormattedCharSequence text = this.fitToWidth(title, width - detailWidth - LABEL_END_PADDING);
        AvelTextEffects.drawBold(graphics, this.font, text, x + TEXT_PADDING, y + TEXT_TOP, color(ACCENT_LIGHT));
    }

    void renderSectionHeader(GuiGraphics graphics, int x, int y, int width, Component title, boolean isHovered) {
        graphics.fill(x, y, x + width, y + ROW_HEIGHT, isHovered ? color(HOVER) : color(HEADER));
        int textColor = isHovered ? color(ACCENT_LIGHT) : color(ACCENT);
        int markLeft = x + TEXT_PADDING;
        int markBottom = y + TEXT_TOP + 2 * SECTION_MARK_WIDTH - 1;
        for (int column = 0; column < SECTION_MARK_WIDTH; column++) {
            graphics.fill(markLeft + column, y + TEXT_TOP + column, markLeft + column + 1, markBottom - column, textColor);
        }
        int textLeft = markLeft + SECTION_MARK_WIDTH + SECTION_MARK_GAP;
        FormattedCharSequence text = this.fitToWidth(title, width - (textLeft - x) - LABEL_END_PADDING);
        graphics.drawString(this.font, text, textLeft, y + TEXT_TOP, textColor);
    }

    void renderLabel(GuiGraphics graphics, int x, int y, int width, Component label, int color, int controlWidth) {
        FormattedCharSequence text = this.fitToWidth(label, width - controlWidth - LABEL_END_PADDING);
        graphics.drawString(this.font, text, x + TEXT_PADDING, y + TEXT_TOP, color);
    }

    int renderValue(GuiGraphics graphics, int right, int y, Component value, int maxWidth, int color) {
        boolean isBold = value.getStyle().isBold();
        Component plain = isBold ? value.copy().withStyle(style -> style.withBold(false)) : value;
        if (AvelTextEffects.isShaking(plain)) {
            int shakingWidth = this.font.width(plain);
            AvelTextEffects.drawShaking(graphics, this.font, plain, right - TEXT_PADDING - shakingWidth, y + TEXT_TOP, color, isBold);
            return TEXT_PADDING + shakingWidth;
        }
        FormattedCharSequence text = this.fitToWidth(plain, maxWidth);
        int textWidth = this.font.width(text);
        int textLeft = right - TEXT_PADDING - textWidth;
        if (isBold) AvelTextEffects.drawBold(graphics, this.font, text, textLeft, y + TEXT_TOP, color);
        else graphics.drawString(this.font, text, textLeft, y + TEXT_TOP, color);
        return TEXT_PADDING + textWidth;
    }

    int renderLink(GuiGraphics graphics, int right, int y, Component label, int maxWidth, boolean isActive) {
        Component link = isActive ? Component.empty().append(label.copy().withStyle(ChatFormatting.UNDERLINE)).append(LINK_SUFFIX.copy().withStyle(style -> style.withColor(color(ACCENT)))) : disabledText(label);
        return this.renderValue(graphics, right, y, link, maxWidth, color(TEXT));
    }

    void renderDetailLine(GuiGraphics graphics, int x, int y, int width, Component text) {
        graphics.drawString(this.font, this.fitToWidth(text, width - 2 * TEXT_PADDING), x + TEXT_PADDING, y + DETAIL_TEXT_TOP, color(MUTED));
    }

    static int renderTickBox(GuiGraphics graphics, int right, int y, boolean isChecked, boolean isEnabled) {
        int left = right - TEXT_PADDING - TICK_BOX_SIZE;
        int top = y + (ROW_HEIGHT - TICK_BOX_SIZE) / 2;
        int boxRight = left + TICK_BOX_SIZE;
        int boxBottom = top + TICK_BOX_SIZE;
        int color = tickBoxColor(isChecked, isEnabled);
        if (isChecked) {
            graphics.fill(left + TICK_BOX_CHECK_INSET, top + TICK_BOX_CHECK_INSET, boxRight - TICK_BOX_CHECK_INSET, boxBottom - TICK_BOX_CHECK_INSET, color);
        }
        if (isEnabled) renderBorder(graphics, left, top, boxRight, boxBottom, color);
        else renderCorners(graphics, left, top, boxRight, boxBottom, color);
        return left;
    }

    static boolean isOverTickBox(double mouseX, int right) {
        int left = right - TEXT_PADDING - TICK_BOX_SIZE;
        return mouseX >= left - TICK_BOX_HIT_SLOP && mouseX < left + TICK_BOX_SIZE + TICK_BOX_HIT_SLOP;
    }

    private static int tickBoxColor(boolean isChecked, boolean isEnabled) {
        if (!isEnabled) return color(MUTED);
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

    public static void renderControl(GuiGraphics graphics, int left, int top, int right, int bottom, boolean isLit, boolean isSelected) {
        graphics.fill(left, top, right, bottom, isLit ? CONTROL_LIT : CONTROL);
        int borderColor = isSelected ? CONTROL_BORDER_SELECTED : isLit ? CONTROL_BORDER_LIT : CONTROL_BORDER;
        renderBorder(graphics, left, top, right, bottom, borderColor);
    }

    public static int controlLabelColor(boolean isActive, boolean isLit) {
        if (!isActive) return CONTROL_LABEL_DISABLED;
        return isLit ? CONTROL_LABEL_LIT : CONTROL_LABEL;
    }

    public static void renderSliderControl(GuiGraphics graphics, int left, int top, int right, int bottom, double position, boolean isActive, boolean isLit) {
        boolean isActiveLit = isActive && isLit;
        int trackTop = (top + bottom - SLIDER_TRACK_HEIGHT) / 2;
        int trackBottom = trackTop + SLIDER_TRACK_HEIGHT;
        renderControl(graphics, left, trackTop, right, trackBottom, isActiveLit, false);
        int thumbLeft = left + (int) Math.round(position * (right - left - SLIDER_THUMB_WIDTH));
        if (isActive) {
            graphics.fill(left + LINE_THICKNESS, trackTop + LINE_THICKNESS, thumbLeft, trackBottom - LINE_THICKNESS, color(ACCENT));
        }
        graphics.fill(thumbLeft, top, thumbLeft + SLIDER_THUMB_WIDTH, bottom, controlLabelColor(isActive, isActiveLit));
    }

    int renderSlider(GuiGraphics graphics, int right, int trim, int y, Component value, int maxWidth, double position, boolean isActive, boolean isLit) {
        int sliderLeft = sliderLeft(right);
        int top = y + (ROW_HEIGHT - SLIDER_HEIGHT) / 2;
        renderSliderControl(graphics, sliderLeft, top, sliderLeft + SLIDER_WIDTH - trim, top + SLIDER_HEIGHT, position, isActive, isLit);
        return this.renderValue(graphics, sliderLeft, y, value, maxWidth, isActive ? color(TEXT) : color(MUTED)) + right - sliderLeft;
    }

    static double sliderPosition(double mouseX, int right, int trim) {
        double trackLeft = sliderLeft(right) + SLIDER_THUMB_WIDTH / 2.0;
        return Mth.clamp((mouseX - trackLeft) / (SLIDER_WIDTH - trim - SLIDER_THUMB_WIDTH), 0.0, 1.0);
    }

    static boolean isOverSlider(double mouseX, int right, int trim) {
        int sliderLeft = sliderLeft(right);
        return mouseX >= sliderLeft && mouseX < sliderLeft + SLIDER_WIDTH - trim;
    }

    private static int sliderLeft(int right) {
        return right - TEXT_PADDING - SLIDER_WIDTH;
    }

    static Component disabledText(Component text) {
        return text.copy().withStyle(style -> style.withStrikethrough(true).withColor(color(MUTED)));
    }

    static void renderScrollbar(GuiGraphics graphics, int x, int top, int bottom, double scroll, int contentHeight) {
        int visibleHeight = bottom - top;
        if (contentHeight <= visibleHeight) return;
        int thumbHeight = scrollThumbLength(visibleHeight, contentHeight);
        double scrolledFraction = scroll / (contentHeight - visibleHeight);
        int thumbTop = top + (int) ((visibleHeight - thumbHeight) * scrolledFraction);
        graphics.fill(x, top, x + SCROLLBAR_WIDTH, bottom, color(SCROLL_TRACK));
        graphics.fill(x, thumbTop, x + SCROLLBAR_WIDTH, thumbTop + thumbHeight, color(SCROLL_THUMB));
    }

    static void renderHorizontalScrollbar(GuiGraphics graphics, int y, int left, int right, double scroll, int contentWidth) {
        int visibleWidth = right - left;
        if (contentWidth <= visibleWidth) return;
        int thumbWidth = scrollThumbLength(visibleWidth, contentWidth);
        int thumbLeft = left + (int) ((visibleWidth - thumbWidth) * (scroll / (contentWidth - visibleWidth)));
        graphics.fill(left, y, right, y + SCROLLBAR_WIDTH, color(SCROLL_TRACK));
        graphics.fill(thumbLeft, y, thumbLeft + thumbWidth, y + SCROLLBAR_WIDTH, color(SCROLL_THUMB));
    }

    static boolean isOverScrollbar(double mouseX, double mouseY, int x, int top, int bottom) {
        return mouseX >= x - SCROLLBAR_HIT_SLOP && mouseX < x + SCROLLBAR_WIDTH + SCROLLBAR_HIT_SLOP && mouseY >= top && mouseY < bottom;
    }

    static double scrollAt(double mouseY, int top, int bottom, int contentHeight) {
        int visibleHeight = bottom - top;
        if (contentHeight <= visibleHeight) return 0.0;
        int thumbHeight = scrollThumbLength(visibleHeight, contentHeight);
        double fraction = Mth.clamp((mouseY - top - thumbHeight / 2.0) / (visibleHeight - thumbHeight), 0.0, 1.0);
        return fraction * (contentHeight - visibleHeight);
    }

    private static int scrollThumbLength(int visibleLength, int contentLength) {
        return Math.max(ROW_HEIGHT, visibleLength * visibleLength / contentLength);
    }

    void renderTooltip(GuiGraphics graphics, int rowX, int rowY, int rowWidth, int rowHeight, int listTop, int listBottom, int anchorX, Component description, Component footer) {
        int areaLeft = rowX + ROW_INSET;
        int areaRight = rowX + rowWidth - ROW_INSET;
        int wrapWidth = Math.min(areaRight - areaLeft, TOOLTIP_MAX_WIDTH) - 2 * TOOLTIP_PADDING;
        List<FormattedCharSequence> descriptionLines = this.splitLines(description, wrapWidth);
        List<FormattedCharSequence> footerLines = this.splitLines(footer, wrapWidth);
        int footerWidth = footerLines.size() == 1 ? AvelTextEffects.widthWithEffects(this.font, footer) : this.widestLine(footerLines);
        int boxWidth = Math.max(this.widestLine(descriptionLines), footerWidth) + 2 * TOOLTIP_PADDING;
        int boxLeft = Mth.clamp(anchorX - boxWidth / 2, areaLeft, areaRight - boxWidth);
        boolean hasBothParagraphs = !descriptionLines.isEmpty() && !footerLines.isEmpty();
        int paragraphGap = hasBothParagraphs ? TOOLTIP_PARAGRAPH_GAP - this.lastLineSpacing() : 0;
        int lineCount = descriptionLines.size() + footerLines.size();
        int boxHeight = 2 * TOOLTIP_PADDING + lineCount * TOOLTIP_LINE_HEIGHT - this.lastLineSpacing() + paragraphGap;
        int boxTop = tooltipTop(rowY, rowHeight, listTop, listBottom, boxHeight);
        int boxBottom = Math.min(listBottom, boxTop + boxHeight);
        beginTooltipLayer(graphics);
        graphics.enableScissor(boxLeft, boxTop, boxLeft + boxWidth, boxBottom);
        graphics.fill(boxLeft, boxTop, boxLeft + boxWidth, boxBottom, color(TOOLTIP));
        int textLeft = boxLeft + TOOLTIP_PADDING;
        int textY = this.renderLines(graphics, descriptionLines, textLeft, boxTop + TOOLTIP_PADDING, color(TEXT));
        if (footerLines.size() == 1) {
            AvelTextEffects.drawWithEffects(graphics, this.font, footer, textLeft, textY + paragraphGap, color(MUTED));
        } else {
            this.renderLines(graphics, footerLines, textLeft, textY + paragraphGap, color(MUTED));
        }
        graphics.disableScissor();
        endTooltipLayer(graphics);
    }

    private static void endTooltipLayer(GuiGraphics graphics) {
        //#if MC < 26.3
        graphics.pose().popPose();
        //#endif
    }

    private List<FormattedCharSequence> splitLines(Component text, int width) {
        return text == null ? List.of() : this.font.split(text, width);
    }

    private int widestLine(List<FormattedCharSequence> lines) {
        int width = 0;
        for (FormattedCharSequence line : lines) width = Math.max(width, this.font.width(line));
        return width;
    }

    private int lastLineSpacing() {
        return TOOLTIP_LINE_HEIGHT - this.font.lineHeight;
    }

    private static int tooltipTop(int rowY, int rowHeight, int listTop, int listBottom, int boxHeight) {
        int aboveRow = rowY - ROW_INSET - boxHeight;
        int roomAbove = rowY - ROW_INSET - listTop;
        int roomBelow = listBottom - (rowY + rowHeight + ROW_INSET);
        boolean fitsAbove = boxHeight <= roomAbove || roomAbove >= roomBelow;
        return fitsAbove ? Math.max(listTop, aboveRow) : rowY + rowHeight + ROW_INSET;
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
        return fitToWidth(this.font, text, width);
    }

    public static FormattedCharSequence fitToWidth(Font font, Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        FormattedText head = font.substrByWidth(text, Math.max(0, width - font.width(ELLIPSIS)));
        return Language.getInstance().getVisualOrder(FormattedText.composite(head, ELLIPSIS));
    }

    void playClickSound() {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, CLICK_SOUND_PITCH));
    }

    int linkWidth(Component label) {
        return this.font.width(label) + this.font.width(LINK_SUFFIX);
    }

//#if MC < 1.21.1
    //$$ private void renderLegacyBackground(GuiGraphics graphics, AvelMenuPainter painter, int mouseX, int mouseY) {
        //$$ if (this.showsWorld()) {
            //$$ this.renderPanelBackground(graphics, mouseX, mouseY);
        //$$ } else {
            //$$ this.renderBackground(graphics);
            //$$ painter.paint(graphics, AvelMenuLayer.Placement.BACKGROUND, mouseX, mouseY);
        //$$ }
    //$$ }
//#endif

//#if MC >= 26.3
    //$$ private static void beginTooltipLayer(GuiGraphics graphics) {
        //$$ graphics.nextStratum();
    //$$ }
//#else
    private static void beginTooltipLayer(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, TOOLTIP_Z_OFFSET);
    }
//#endif

//#if MC >= 1.21.1
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.showsWorld()) {
            this.renderPanelBackground(graphics, mouseX, mouseY);
            return;
        }
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        AvelMenuPainter.get().paint(graphics, AvelMenuLayer.Placement.BACKGROUND, mouseX, mouseY);
    }
//#endif
}
