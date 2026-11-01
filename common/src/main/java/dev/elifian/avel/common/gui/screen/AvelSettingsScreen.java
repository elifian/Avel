package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_DARK;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_LIGHT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HOVER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ROW;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_TRACK;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.compat.sodium.config.AvelPackButtonLabel;
import dev.elifian.avel.common.gui.AvelTextEffects;
import dev.elifian.avel.common.gui.option.AvelImpact;
import dev.elifian.avel.common.gui.option.AvelSettingsChanges;
import dev.elifian.avel.common.gui.option.AvelSettingsOption;
import dev.elifian.avel.common.gui.option.AvelSettingsOption.Action;
import dev.elifian.avel.common.gui.option.AvelSettingsOption.Cycle;
import dev.elifian.avel.common.gui.option.AvelSettingsOption.Slider;
import dev.elifian.avel.common.gui.option.AvelSettingsOption.Toggle;
import dev.elifian.avel.common.gui.option.AvelSettingsPages;
import dev.elifian.avel.common.gui.option.AvelSettingsPages.Page;
import dev.elifian.avel.common.gui.option.AvelSystemStatus;
import dev.elifian.avel.common.gui.option.AvelVideoMemoryLabel;
import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import dev.elifian.avel.common.gui.widget.AvelFlatButton;
import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

public class AvelSettingsScreen extends AvelStyledScreen {
    private static final int MAX_PAGE_LIST_WIDTH = 125;
    private static final int PAGE_LIST_TOP_GAP = 2;
    private static final int MOD_HEADER_HEIGHT = 27;
    private static final int PAGE_TEXT_LEFT = 8;
    private static final int SELECTION_BAR_WIDTH = 3;
    private static final int TOOLTIP_PADDING = 4;
    private static final int SECTION_FOCUS_LEAD_ROWS = 3;
    private static final FormattedCharSequence MOD_NAME = Component.literal("Avel").getVisualOrderText();
    private static final Component INTEGRATIONS_TITLE = Component.translatable("avel.video.page.integrations");
    private static final Component CYCLE_HINT = Component.translatable("avel.options.profile.hint");
    private static final int INTEGRATIONS_DIVIDER_HEIGHT = 16;
    private static final int INTEGRATIONS_LINE_GAP = 4;
    private static final int CYCLE_HINT_GAP = 4;
    private static final int HIGHLIGHT_ALPHA = 0x30000000;
    private static final int HIGHLIGHT_BAR_WIDTH = 2;
    private static final int RGB_MASK = 0x00FFFFFF;
    private static final int OPAQUE = 0xFF000000;
    private static final int PREVIEW_ROW_BACKGROUND = 0x80000000;
    private static final int STATUS_LINE_HEIGHT = 10;
    private static final int STATUS_GROUP_GAP = 6;
    private static final int STATUS_BOTTOM_PADDING = 6;
    private static final int STATUS_HOVER_PADDING = 3;
    private static final int PACK_STATUS_LINES = 2;
    private static final int FIXED_STATUS_LINES = PACK_STATUS_LINES + 3;
    private static final int MAX_GPU_LINES = 2;
    private static final int GPU_NAME_GAP = 2;
    private static final int VIDEO_MEMORY_BAR_HEIGHT = 2;
    private static final int NO_STATUS = -1;

    private final AvelSettingsChanges changes = new AvelSettingsChanges();
    private final List<Page> pages;
    private final List<Line> lines = new ArrayList<>();
    private final int[] pageOffsets;
    private final int integrationStart;
    private int pageIndex;
    private int contentLeft;
    private int contentRight;
    private int contentTop;
    private int contentBottom;
    private int pageListRight;
    private int listLeft;
    private int listRight;
    private int listBottom;
    private double scroll;
    private Slider draggedSlider;
    private double draggedPosition;
    private AvelFlatButton applyButton;
    private AvelFlatButton doneButton;
    private int packStatusTop = NO_STATUS;

    public AvelSettingsScreen(Screen parent) {
        super(Component.translatable("avel.button.shader_settings"), parent);
        this.pages = AvelSettingsPages.create(this.changes);
        this.pageOffsets = new int[this.pages.size()];
        int firstIntegration = this.pages.size();
        for (int i = this.pages.size() - 1; i >= 0; i--) {
            if (this.pages.get(i).isIntegration()) firstIntegration = i;
        }
        this.integrationStart = firstIntegration;
    }

    @Override
    protected void init() {
        AvelGpuSensors.start(AvelSystemStatus.gpuName());
        this.contentLeft = MARGIN;
        this.contentRight = this.width - MARGIN;
        this.contentTop = MARGIN;
        this.contentBottom = this.height - MARGIN;
        this.pageListRight = this.contentLeft + this.pageListWidth();
        this.listLeft = this.pageListRight + MARGIN;
        this.listRight = this.contentRight - SCROLLBAR_SPACE;
        int buttonTop = this.contentBottom - MARGIN - BUTTON_HEIGHT;
        this.listBottom = buttonTop - MARGIN;
        int doneLeft = this.contentRight - MARGIN - BUTTON_WIDTH;
        this.applyButton = this.addRenderableWidget(new AvelFlatButton(doneLeft - MARGIN - BUTTON_WIDTH, buttonTop, BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable("avel.options.apply"), this.changes::apply));
        this.doneButton = this.addRenderableWidget(new AvelFlatButton(doneLeft, buttonTop, BUTTON_WIDTH, BUTTON_HEIGHT, CommonComponents.GUI_DONE, this::onClose));
        this.setPreviewButtonsVisible(!this.isHoldingPreview());
        this.layOutLines();
    }

    private int pageListWidth() {
        int textWidth = this.font.width(MOD_NAME) + 1;
        for (AvelSettingsPages.Page page : this.pages) textWidth = Math.max(textWidth, this.font.width(page.title()));
        if (this.integrationStart < this.pages.size()) {
            textWidth = Math.max(textWidth, this.font.width(INTEGRATIONS_TITLE) + INTEGRATIONS_LINE_GAP);
        }
        textWidth = Math.max(textWidth, this.font.width(videoMemoryLine()));
        return Math.min(MAX_PAGE_LIST_WIDTH, PAGE_TEXT_LEFT + textWidth + PAGE_TEXT_LEFT + SELECTION_BAR_WIDTH);
    }

    private int pageTextWidth() {
        return this.pageListRight - this.contentLeft - PAGE_TEXT_LEFT - SELECTION_BAR_WIDTH - PAGE_TEXT_LEFT;
    }

    private static Component videoMemoryLine() {
        return Component.translatable("avel.status.video_memory", AvelVideoMemoryLabel.current());
    }

    private void layOutLines() {
        this.lines.clear();
        int y = 0;
        for (int i = 0; i < this.pages.size(); i++) {
            if (i > 0) y += SECTION_GAP;
            this.pageOffsets[i] = y;
            y += ROW_HEIGHT;
            for (List<AvelSettingsOption> group : this.pages.get(i).groups()) {
                y += GROUP_GAP;
                for (AvelSettingsOption option : group) {
                    this.lines.add(new Line(y, option));
                    y += ROW_HEIGHT;
                }
            }
        }
        this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
    }

    private int focusedPage() {
        if (this.maxScroll() > 0 && this.scroll >= this.maxScroll()) return this.pageOffsets.length - 1;
        int focused = 0;
        for (int i = 0; i < this.pageOffsets.length; i++) {
            if (this.pageOffsets[i] <= this.scroll + SECTION_FOCUS_LEAD_ROWS * ROW_HEIGHT) focused = i;
        }
        return focused;
    }

    @Override
    AvelMenuScreen menuScreen() {
        return AvelMenuScreen.SETTINGS;
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.applyButton.active = this.changes.hasChanges();
        if (this.isHoldingPreview()) {
            this.renderHeldRow(graphics);
            return;
        }
        this.renderPageList(graphics, mouseX, mouseY);
        Line hovered = this.renderOptions(graphics, mouseX, mouseY);
        renderScrollbar(graphics, this.listRight + MARGIN, this.listTop(), this.listBottom, this.scroll, this.contentHeight());
        if (hovered != null && this.draggedSlider == null) this.renderOptionTooltip(graphics, hovered, mouseX);
    }

    private void renderHeldRow(GuiGraphics graphics) {
        int y = this.lineTop(this.lineOf(this.draggedSlider));
        int rowLeft = this.rowLeft();
        graphics.fill(rowLeft, y, this.listRight, y + ROW_HEIGHT, PREVIEW_ROW_BACKGROUND);
        this.renderOptionRow(graphics, this.draggedSlider, rowLeft, y, this.listRight - rowLeft, true);
    }

    private void renderPageList(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fillGradient(this.contentLeft, this.contentTop, this.pageListRight, this.contentBottom, color(ROW), color(HEADER));
        int headerTop = this.modHeaderTop();
        AvelTextEffects.drawBold(graphics, this.font, MOD_NAME, this.contentLeft + PAGE_TEXT_LEFT, headerTop + (MOD_HEADER_HEIGHT - this.font.lineHeight + 1) / 2, color(ACCENT_LIGHT));
        for (int i = 0; i < this.pages.size(); i++) {
            int top = this.pageTop(i);
            if (i == this.integrationStart) this.renderIntegrationsDivider(graphics, top - INTEGRATIONS_DIVIDER_HEIGHT);
            boolean isSelected = i == this.pageIndex;
            boolean isHovered = isInside(mouseX, mouseY, this.contentLeft, top, this.pageListRight, top + ROW_HEIGHT);
            if (isHovered || isSelected) {
                graphics.fill(this.contentLeft, top, this.pageListRight, top + ROW_HEIGHT, isHovered ? color(HOVER) : color(HEADER));
            }
            if (isSelected) {
                graphics.fill(this.pageListRight - SELECTION_BAR_WIDTH, top, this.pageListRight, top + ROW_HEIGHT, color(ACCENT_LIGHT));
            }
            int textColor = isSelected ? color(ACCENT_LIGHT) : isHovered ? color(ACCENT) : color(ACCENT_DARK);
            graphics.drawString(this.font, this.fitToWidth(this.pages.get(i).title(), this.pageTextWidth()), this.contentLeft + PAGE_TEXT_LEFT, top + (ROW_HEIGHT - this.font.lineHeight + 1) / 2, textColor);
        }
        this.renderStatus(graphics, mouseX, mouseY);
    }

    private void renderStatus(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = this.contentLeft + PAGE_TEXT_LEFT;
        int width = this.pageTextWidth();
        List<FormattedCharSequence> gpuLines = this.font.split(Component.literal(AvelSystemStatus.gpuName()), width);
        int gpuLineCount = Math.min(gpuLines.size(), MAX_GPU_LINES);
        float videoMemoryFraction = AvelVideoMemoryLabel.usedFraction();
        boolean hasVideoMemoryBar = videoMemoryFraction != AvelVideoMemoryLabel.UNKNOWN_FRACTION;
        int top = this.contentBottom - STATUS_BOTTOM_PADDING - (hasVideoMemoryBar ? VIDEO_MEMORY_BAR_HEIGHT : 0) - GPU_NAME_GAP
                - (FIXED_STATUS_LINES + gpuLineCount) * STATUS_LINE_HEIGHT - 2 * STATUS_GROUP_GAP;
        boolean fits = top - STATUS_GROUP_GAP >= this.pageTop(this.pages.size() - 1) + ROW_HEIGHT;
        this.packStatusTop = fits ? top : NO_STATUS;
        if (!fits) return;
        if (this.isOverPackStatus(mouseX, mouseY)) {
            graphics.fill(this.contentLeft, top - STATUS_HOVER_PADDING, this.pageListRight, this.packStatusBottom(), color(HOVER));
        }
        int y = top;
        graphics.drawString(this.font, this.fitToWidth(AvelPackScreen.currentPackLabel(), width), left, y, color(TEXT));
        y += STATUS_LINE_HEIGHT;
        graphics.drawString(this.font, this.fitToWidth(AvelSystemStatus.packState(), width), left, y, color(MUTED));
        y += STATUS_LINE_HEIGHT + STATUS_GROUP_GAP;
        int gpuTop = y;
        int gpuHoverTop = gpuTop - STATUS_HOVER_PADDING;
        int gpuHoverBottom = gpuTop + gpuLineCount * STATUS_LINE_HEIGHT + GPU_NAME_GAP - (STATUS_LINE_HEIGHT - this.font.lineHeight);
        boolean isOverGpu = isInside(mouseX, mouseY, this.contentLeft, gpuHoverTop, this.pageListRight, gpuHoverBottom);
        if (isOverGpu) graphics.fill(this.contentLeft, gpuHoverTop, this.pageListRight, gpuHoverBottom, color(HOVER));
        for (int i = 0; i < gpuLineCount; i++) {
            graphics.drawString(this.font, gpuLines.get(i), left, y, color(TEXT));
            y += STATUS_LINE_HEIGHT;
        }
        y += GPU_NAME_GAP;
        graphics.drawString(this.font, this.fitToWidth(AvelSystemStatus.api(), width), left, y, color(MUTED));
        y += STATUS_LINE_HEIGHT;
        graphics.drawString(this.font, this.fitToWidth(AvelSystemStatus.driver(), width), left, y, color(MUTED));
        y += STATUS_LINE_HEIGHT + STATUS_GROUP_GAP;
        graphics.drawString(this.font, this.fitToWidth(videoMemoryLine(), width), left, y, color(MUTED));
        y += STATUS_LINE_HEIGHT;
        if (hasVideoMemoryBar) {
            graphics.fill(left, y, left + width, y + VIDEO_MEMORY_BAR_HEIGHT, color(SCROLL_TRACK));
            float memoryFraction = Mth.clamp(videoMemoryFraction, 0.0f, 1.0f);
            graphics.fill(left, y, left + Math.round(width * memoryFraction), y + VIDEO_MEMORY_BAR_HEIGHT, color(ACCENT));
        }
        List<Component> sensors = AvelSystemStatus.sensors();
        if (isOverGpu && !sensors.isEmpty()) {
            int textWidth = sensors.stream()
                    .mapToInt(this.font::width)
                    .max()
                    .getAsInt();
            int columnWidth = this.pageListRight - this.contentLeft;
            int tooltipWidth = Math.max(columnWidth, textWidth + 2 * (TOOLTIP_PADDING + ROW_INSET));
            this.renderTooltip(graphics, this.contentLeft - (tooltipWidth - columnWidth) / 2, gpuHoverTop, tooltipWidth, gpuHoverBottom - gpuHoverTop, this.contentTop, this.contentBottom, this.contentLeft + columnWidth / 2, ComponentUtils.formatList(sensors, Component.literal("\n")), null);
        }
    }

    private boolean isOverPackStatus(double mouseX, double mouseY) {
        return this.packStatusTop != NO_STATUS && isInside(mouseX, mouseY, this.contentLeft, this.packStatusTop - STATUS_HOVER_PADDING, this.pageListRight, this.packStatusBottom());
    }

    private int packStatusBottom() {
        return this.statusHoverBottom(this.packStatusTop, PACK_STATUS_LINES);
    }

    private int statusHoverBottom(int top, int lines) {
        return top + lines * STATUS_LINE_HEIGHT + STATUS_HOVER_PADDING - (STATUS_LINE_HEIGHT - this.font.lineHeight);
    }

    private void renderIntegrationsDivider(GuiGraphics graphics, int top) {
        int textLeft = this.contentLeft + PAGE_TEXT_LEFT;
        graphics.drawString(this.font, INTEGRATIONS_TITLE, textLeft, top + (INTEGRATIONS_DIVIDER_HEIGHT - this.font.lineHeight) / 2 + 1, color(ACCENT_DARK));
        int lineLeft = textLeft + this.font.width(INTEGRATIONS_TITLE) + INTEGRATIONS_LINE_GAP;
        int lineY = top + INTEGRATIONS_DIVIDER_HEIGHT / 2;
        graphics.fill(lineLeft, lineY, this.pageListRight - PAGE_TEXT_LEFT, lineY + 1, color(ACCENT_DARK));
    }

    private int modHeaderTop() {
        return this.contentTop + PAGE_LIST_TOP_GAP;
    }

    private int pageTop(int index) {
        int dividerHeight = index >= this.integrationStart ? INTEGRATIONS_DIVIDER_HEIGHT : 0;
        return this.modHeaderTop() + MOD_HEADER_HEIGHT + index * ROW_HEIGHT + dividerHeight;
    }

    private Line renderOptions(GuiGraphics graphics, int mouseX, int mouseY) {
        int listTop = this.listTop();
        boolean isMouseInList = mouseY >= listTop && mouseY < this.listBottom;
        graphics.enableScissor(this.listLeft, listTop, this.listRight, this.listBottom);
        int rowLeft = this.rowLeft();
        int rowWidth = this.listRight - rowLeft;
        for (int i = 0; i < this.pages.size(); i++) {
            int headerTop = listTop + this.pageOffsets[i] - (int) this.scroll;
            if (headerTop + ROW_HEIGHT > listTop && headerTop < this.listBottom) {
                this.renderSectionHeader(graphics, this.listLeft, headerTop, this.listRight - this.listLeft, this.pages.get(i).title(), false);
            }
        }
        Line hovered = null;
        for (Line line : this.lines) {
            int y = this.lineTop(line);
            if (y + ROW_HEIGHT <= listTop || y >= this.listBottom) continue;
            boolean isHovered = isMouseInList && isInside(mouseX, mouseY, rowLeft, y, this.listRight, y + ROW_HEIGHT);
            if (isHovered) hovered = line;
            renderRowBackground(graphics, rowLeft, y, rowWidth, ROW_HEIGHT, isHovered);
            if (line.option().isChanged()) renderRowMarker(graphics, rowLeft, y, ROW_HEIGHT);
            this.renderOptionRow(graphics, line.option(), rowLeft, y, rowWidth, isHovered);
        }
        graphics.disableScissor();
        return hovered;
    }

    private void renderOptionRow(GuiGraphics graphics, AvelSettingsOption option, int rowLeft, int y, int rowWidth, boolean isHovered) {
        boolean isActive = option.isActive();
        int right = this.listRight;
        int controlWidth;
        if (option instanceof Toggle toggle) {
            renderTickBox(graphics, right, y, toggle.value().getAsBoolean(), isActive);
            controlWidth = TICK_BOX_CONTROL_WIDTH;
        } else if (option instanceof Slider slider) {
            double position = this.sliderPositionOf(slider);
            Component value = isActive ? slider.label().apply(position) : disabledText(slider.label().apply(position));
            controlWidth = this.renderSlider(graphics, right, sliderTrim(slider), y, value, this.valueMaxWidth(), position, isActive, isHovered || slider == this.draggedSlider);
            if (slider.hasCheckBox()) {
                renderTickBox(graphics, right, y, slider.checked().getAsBoolean(), slider.active().getAsBoolean());
                controlWidth = Math.max(controlWidth, TICK_BOX_CONTROL_WIDTH);
            }
        } else if (option instanceof Cycle cycle) {
            controlWidth = this.renderCycle(graphics, cycle, y, isActive, isHovered);
        } else {
            controlWidth = this.renderAction(graphics, (Action) option, rowLeft, y, rowWidth, isActive);
        }
        Component shownName = isActive ? option.name() : disabledText(option.name());
        this.renderLabel(graphics, rowLeft, y, rowWidth, shownName, isActive ? color(TEXT) : color(MUTED), controlWidth);
    }

    private int renderCycle(GuiGraphics graphics, Cycle cycle, int y, boolean isActive, boolean isHovered) {
        int tickWidth = 0;
        if (cycle.hasCheckBox()) {
            renderTickBox(graphics, this.listRight, y, cycle.checked().getAsBoolean(), cycle.active().getAsBoolean());
            tickWidth = TICK_BOX_TRIM;
        }
        int valueRight = this.listRight - tickWidth;
        Component label = cycle.label().get();
        Component shownLabel = isActive ? label : disabledText(label);
        int width = this.renderValue(graphics, valueRight, y, shownLabel, this.valueMaxWidth(), isActive ? color(TEXT) : color(MUTED));
        if (isActive && isHovered) {
            int hintLeft = valueRight - width - CYCLE_HINT_GAP - this.font.width(CYCLE_HINT);
            graphics.drawString(this.font, CYCLE_HINT, hintLeft, y + (ROW_HEIGHT - this.font.lineHeight + 1) / 2, color(MUTED));
        }
        return width + tickWidth;
    }

    private int renderAction(GuiGraphics graphics, Action action, int rowLeft, int y, int rowWidth, boolean isActive) {
        int right = this.listRight;
        if (action.isHighlighted()) {
            graphics.fill(rowLeft, y, right, y + ROW_HEIGHT, color(ACCENT) & RGB_MASK | HIGHLIGHT_ALPHA);
            graphics.fill(rowLeft, y, rowLeft + HIGHLIGHT_BAR_WIDTH, y + ROW_HEIGHT, color(ACCENT) | OPAQUE);
        }
        int tickWidth = 0;
        if (action.hasCheckBox()) {
            renderTickBox(graphics, right, y, action.checked().getAsBoolean(), isActive);
            tickWidth = TICK_BOX_TRIM;
        }
        int linkRight = right - tickWidth;
        if (!action.isHighlighted()) {
            return this.renderLink(graphics, linkRight, y, action.label().get(), this.valueMaxWidth(), isActive) + tickWidth;
        }
        Component pack = AvelPackButtonLabel.currentPackWithArrow(this.font, rowWidth, color(ACCENT));
        Component shownPack = isActive ? pack : disabledText(pack);
        return this.renderValue(graphics, linkRight, y, shownPack, this.valueMaxWidth(), color(TEXT)) + tickWidth;
    }

    private double sliderPositionOf(Slider slider) {
        return slider == this.draggedSlider ? this.draggedPosition : Mth.clamp(slider.position().getAsDouble(), 0.0, 1.0);
    }

    private static int sliderTrim(Slider slider) {
        return slider.hasCheckBox() ? TICK_BOX_TRIM : NO_SLIDER_TRIM;
    }

    private int valueMaxWidth() {
        return (this.listRight - this.rowLeft()) / 2;
    }

    private void renderOptionTooltip(GuiGraphics graphics, Line line, int mouseX) {
        AvelImpact impact = line.option().impact();
        this.renderTooltip(graphics, this.rowLeft(), this.lineTop(line), this.listRight - this.rowLeft(), ROW_HEIGHT, this.listTop(), this.listBottom, mouseX, line.option().tooltip(), impact == null ? null : impact.label());
    }

    @Override
    boolean showsWorld() {
        return super.showsWorld() || this.isHoldingPreview();
    }

    private boolean isHoldingPreview() {
        return this.draggedSlider != null && this.draggedSlider.hasPreview();
    }

    private void setPreviewButtonsVisible(boolean isVisible) {
        this.applyButton.visible = isVisible;
        this.doneButton.visible = isVisible;
    }

    private void startSliderDrag(Slider slider, double position) {
        this.draggedSlider = slider;
        this.moveSlider(position);
        if (slider.hasPreview()) this.setPreviewButtonsVisible(false);
    }

    private void moveSlider(double position) {
        this.draggedPosition = position;
        if (this.draggedSlider.hasPreview()) this.draggedSlider.preview().accept(position);
    }

    private void releaseSlider() {
        boolean wasHoldingPreview = this.isHoldingPreview();
        this.draggedSlider.apply().accept(this.draggedPosition);
        this.draggedSlider = null;
        if (wasHoldingPreview) {
            AvelRuntimeManager.get().settingsPreview().clear();
            this.setPreviewButtonsVisible(true);
        }
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ int button = event.button();
        //$$ if (super.mouseClicked(mouseX, mouseY, button)) {
//#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
//#endif
            return true;
        }
        if (isOverScrollbar(mouseX, mouseY, this.scrollbarLeft(), this.listTop(), this.listBottom)) {
            return this.startScrollbarDrag(mouseY, this::scrollTo);
        }
        if (this.isOverPackStatus(mouseX, mouseY)) {
            this.playClickSound();
            AvelVideoSettings.openPackPicker(this, () -> {
            });
            return true;
        }
        if (mouseX >= this.contentLeft && mouseX < this.pageListRight) return this.clickPageList(mouseY);
        if (mouseX >= this.rowLeft() && mouseX < this.listRight && mouseY >= this.listTop() && mouseY < this.listBottom) {
            return this.clickOption(mouseX, mouseY, button);
        }
        return false;
    }

    private boolean clickPageList(double mouseY) {
        int headerTop = this.modHeaderTop();
        int selected = mouseY >= headerTop && mouseY < headerTop + MOD_HEADER_HEIGHT ? 0 : -1;
        for (int i = 0; i < this.pages.size(); i++) {
            int top = this.pageTop(i);
            if (mouseY >= top && mouseY < top + ROW_HEIGHT) selected = i;
        }
        if (selected < 0) return false;
        this.playClickSound();
        this.pageIndex = selected;
        this.scroll = Mth.clamp(this.pageOffsets[selected], 0.0, this.maxScroll());
        return true;
    }

    private boolean clickOption(double mouseX, double mouseY, int button) {
        Line line = this.lineAt(mouseY);
        if (line == null) return false;
        int right = this.listRight;
        AvelSettingsOption option = line.option();
        if (option instanceof Slider slider && slider.hasCheckBox() && slider.active().getAsBoolean() && isOverTickBox(mouseX, right)) {
            slider.check().accept(!slider.checked().getAsBoolean());
        } else if (option instanceof Action action && action.hasCheckBox() && action.isActive() && isOverTickBox(mouseX, right)) {
            action.check().run();
        } else if (option instanceof Cycle cycle && cycle.hasCheckBox() && cycle.active().getAsBoolean() && isOverTickBox(mouseX, right)) {
            cycle.check().accept(!cycle.checked().getAsBoolean());
        } else if (!option.isActive()) {
            return false;
        } else if (option instanceof Toggle toggle) {
            toggle.apply().accept(!toggle.value().getAsBoolean());
        } else if (option instanceof Slider slider) {
            if (!isOverSlider(mouseX, right, sliderTrim(slider))) return false;
            this.startSliderDrag(slider, sliderPosition(mouseX, right, sliderTrim(slider)));
        } else if (option instanceof Cycle cycle) {
            if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) return false;
            cycle.step().accept(button == InputConstants.MOUSE_BUTTON_LEFT ? 1 : -1);
        } else if (option instanceof Action action) {
            action.open().accept(this);
        } else {
            return false;
        }
        this.playClickSound();
        return true;
    }

    private Line lineAt(double mouseY) {
        for (Line line : this.lines) {
            int y = this.lineTop(line);
            if (mouseY >= y && mouseY < y + ROW_HEIGHT) return line;
        }
        return null;
    }

    private Line lineOf(AvelSettingsOption option) {
        for (Line line : this.lines) {
            if (line.option() == option) return line;
        }
        return null;
    }

    private int scrollbarLeft() {
        return this.listRight + MARGIN;
    }

    private void scrollTo(double mouseY) {
        this.scroll = scrollAt(mouseY, this.listTop(), this.listBottom, this.contentHeight());
        this.pageIndex = this.focusedPage();
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        //$$ double mouseX = event.x();
//#else
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
//#endif
        if (this.draggedSlider != null) {
            this.moveSlider(sliderPosition(mouseX, this.listRight, sliderTrim(this.draggedSlider)));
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
        if (this.draggedSlider != null) {
            this.releaseSlider();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void removed() {
        AvelRuntimeManager.get().settingsPreview().clear();
        AvelGpuSensors.stop();
        super.removed();
    }

    @Override
    public void onClose() {
        this.changes.apply();
        super.onClose();
    }

    private static boolean isInside(double x, double y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    private int listTop() {
        return this.contentTop + MARGIN;
    }

    private int rowLeft() {
        return this.listLeft + ROW_INSET;
    }

    private int lineTop(Line line) {
        return this.listTop() + line.offset() - (int) this.scroll;
    }

    private int contentHeight() {
        return this.lines.isEmpty() ? ROW_HEIGHT : this.lines.get(this.lines.size() - 1).offset() + ROW_HEIGHT;
    }

    private double maxScroll() {
        return Math.max(0, this.contentHeight() - (this.listBottom - this.listTop()));
    }

    private record Line(int offset, AvelSettingsOption option) {
    }

//#if MC >= 1.21.1
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        this.scroll = Mth.clamp(this.scroll - scrollY * SCROLL_STEP, 0.0, this.maxScroll());
        this.pageIndex = this.focusedPage();
        return true;
    }
//#else
    //$$ @Override
    //$$ public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        //$$ this.scroll = Mth.clamp(this.scroll - delta * SCROLL_STEP, 0.0, this.maxScroll());
        //$$ this.pageIndex = this.focusedPage();
        //$$ return true;
    //$$ }
//#endif
}
