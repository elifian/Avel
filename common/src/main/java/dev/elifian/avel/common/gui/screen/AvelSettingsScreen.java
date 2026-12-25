package dev.elifian.avel.common.gui.screen;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.gui.AvelKeys;
import dev.elifian.avel.common.gui.option.AvelSettingsPages;
import dev.elifian.avel.common.gui.option.AvelSystemStatus;
import dev.elifian.avel.common.gui.option.AvelVideoMemoryLabel;
import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import dev.elifian.avel.common.gui.sodium.AvelPackButtonLabel;
import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.core.screen.ChaosPagedSettingsScreen;
import dev.elifian.chaoslib.core.screen.ChaosSettingsChanges;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption.Action;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//#endif

/** Avel's video settings with the pack and GPU status under the page list. */
public class AvelSettingsScreen extends ChaosPagedSettingsScreen {
    /** The 38x38 mod icon, also shown on Avel's Sodium page. */
    public static final ResourceLocation MOD_ICON = Avel.id("icon/38.png");
    private static final Component MOD_NAME = Component.literal("Avel");
    private static final int TOOLTIP_PADDING = 4;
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

    private final AvelScreenMenu menu = new AvelScreenMenu(name -> null);
    private int packStatusTop = NO_STATUS;

    public AvelSettingsScreen(Screen parent) {
        this(parent, new ChaosSettingsChanges(AvelVideoSettings.get()::commit));
    }

    private AvelSettingsScreen(Screen parent, ChaosSettingsChanges changes) {
        super(Component.translatable("avel.button.shader_settings"), parent, AvelStyledScreen.PALETTE, MOD_NAME, MOD_ICON, changes, AvelSettingsPages.create(changes));
    }

    @Override
    protected void init() {
        AvelGpuSensors.start(AvelSystemStatus.gpuName());
        super.init();
    }

    @Override
    protected int pageListMinTextWidth() {
        return this.font.width(videoMemoryLine());
    }

    private static Component videoMemoryLine() {
        return Component.translatable("avel.status.video_memory", AvelVideoMemoryLabel.current());
    }

    @Override
    protected boolean beginFrame(GuiGraphics graphics, int mouseX, int mouseY) {
        return this.menu.beginFrame(graphics, this.font, AvelMenuScreen.SETTINGS, null);
    }

    @Override
    protected void endFrame(GuiGraphics graphics, int mouseX, int mouseY) {
        this.menu.endFrame(graphics, mouseX, mouseY, this.showsWorld(), 0);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.menu.renderBackground(graphics, mouseX, mouseY, this.showsWorld(), 0, () -> super.renderBackground(graphics, mouseX, mouseY, partialTick));
    }

    private boolean showsWorld() {
        return this.menu.isPreviewing() || this.isHoldingPreview();
    }

    @Override
    protected boolean interceptInput() {
        return this.menu.stopPreview();
    }

    @Override
//#if MC >= 26.3
    //$$ protected boolean shortcutPressed(KeyEvent event) {
//#else
    protected boolean shortcutPressed(int keyCode, int scanCode) {
//#endif
        if (this.minecraft.level != null && AvelKeys.PREVIEW.matches(keyCode, scanCode)) {
            this.menu.startPreview();
            return true;
        }
        return false;
    }

    @Override
    protected void renderPageListFooter(GuiGraphics graphics, int mouseX, int mouseY) {
        int contentLeft = this.pageListLeft();
        int pageListRight = this.pageListRight();
        int left = this.pageTextLeft();
        int width = this.pageTextWidth();
        List<FormattedCharSequence> gpuLines = this.font.split(Component.literal(AvelSystemStatus.gpuName()), width);
        int gpuLineCount = Math.min(gpuLines.size(), MAX_GPU_LINES);
        float videoMemoryFraction = AvelVideoMemoryLabel.usedFraction();
        boolean hasVideoMemoryBar = videoMemoryFraction != AvelVideoMemoryLabel.UNKNOWN_FRACTION;
        int top = this.pageListBottom() - STATUS_BOTTOM_PADDING - (hasVideoMemoryBar ? VIDEO_MEMORY_BAR_HEIGHT : 0) - GPU_NAME_GAP - (FIXED_STATUS_LINES + gpuLineCount) * STATUS_LINE_HEIGHT - 2 * STATUS_GROUP_GAP;
        boolean fits = top - STATUS_GROUP_GAP >= this.pagesBottom();
        this.packStatusTop = fits ? top : NO_STATUS;
        if (!fits) return;
        if (this.isOverPackStatus(mouseX, mouseY)) {
            graphics.fill(contentLeft, top - STATUS_HOVER_PADDING, pageListRight, this.packStatusBottom(), this.palette.hover());
        }
        int y = top;
        graphics.drawString(this.font, this.fitToWidth(AvelPackScreen.currentPackLabel(), width), left, y, this.palette.text());
        y += STATUS_LINE_HEIGHT;
        graphics.drawString(this.font, this.fitToWidth(AvelSystemStatus.packState(), width), left, y, this.palette.muted());
        y += STATUS_LINE_HEIGHT + STATUS_GROUP_GAP;
        int gpuTop = y;
        int gpuHoverTop = gpuTop - STATUS_HOVER_PADDING;
        int gpuHoverBottom = gpuTop + gpuLineCount * STATUS_LINE_HEIGHT + GPU_NAME_GAP - (STATUS_LINE_HEIGHT - this.font.lineHeight);
        boolean isOverGpu = isInside(mouseX, mouseY, contentLeft, gpuHoverTop, pageListRight, gpuHoverBottom);
        if (isOverGpu) graphics.fill(contentLeft, gpuHoverTop, pageListRight, gpuHoverBottom, this.palette.hover());
        for (int i = 0; i < gpuLineCount; i++) {
            graphics.drawString(this.font, gpuLines.get(i), left, y, this.palette.text());
            y += STATUS_LINE_HEIGHT;
        }
        y += GPU_NAME_GAP;
        graphics.drawString(this.font, this.fitToWidth(AvelSystemStatus.api(), width), left, y, this.palette.muted());
        y += STATUS_LINE_HEIGHT;
        graphics.drawString(this.font, this.fitToWidth(AvelSystemStatus.driver(), width), left, y, this.palette.muted());
        y += STATUS_LINE_HEIGHT + STATUS_GROUP_GAP;
        graphics.drawString(this.font, this.fitToWidth(videoMemoryLine(), width), left, y, this.palette.muted());
        y += STATUS_LINE_HEIGHT;
        if (hasVideoMemoryBar) {
            graphics.fill(left, y, left + width, y + VIDEO_MEMORY_BAR_HEIGHT, this.palette.scrollTrack());
            float memoryFraction = Mth.clamp(videoMemoryFraction, 0.0f, 1.0f);
            graphics.fill(left, y, left + Math.round(width * memoryFraction), y + VIDEO_MEMORY_BAR_HEIGHT, this.palette.accent());
        }
        List<Component> sensors = AvelSystemStatus.sensors();
        if (isOverGpu && !sensors.isEmpty()) {
            int textWidth = sensors.stream().mapToInt(this.font::width).max().getAsInt();
            int columnWidth = pageListRight - contentLeft;
            int tooltipWidth = Math.max(columnWidth, textWidth + 2 * (TOOLTIP_PADDING + ROW_INSET));
            Component sensorLines = ComponentUtils.formatList(sensors, Component.literal("\n"));
            this.renderTooltip(graphics, contentLeft - (tooltipWidth - columnWidth) / 2, gpuHoverTop, tooltipWidth, gpuHoverBottom - gpuHoverTop, this.pageListTop(), this.pageListBottom(), contentLeft + columnWidth / 2, sensorLines, null);
        }
    }

    @Override
    protected boolean clickPageListFooter(double mouseX, double mouseY) {
        if (!this.isOverPackStatus(mouseX, mouseY)) return false;
        this.playClickSound();
        AvelVideoSettings.openPackPicker(this, () -> {
        });
        return true;
    }

    private boolean isOverPackStatus(double mouseX, double mouseY) {
        return this.packStatusTop != NO_STATUS && isInside(mouseX, mouseY, this.pageListLeft(), this.packStatusTop - STATUS_HOVER_PADDING, this.pageListRight(), this.packStatusBottom());
    }

    private int packStatusBottom() {
        return this.packStatusTop + PACK_STATUS_LINES * STATUS_LINE_HEIGHT + STATUS_HOVER_PADDING - (STATUS_LINE_HEIGHT - this.font.lineHeight);
    }

    @Override
    protected Component highlightedActionValue(Action action, int rowWidth) {
        return AvelPackButtonLabel.currentPackWithArrow(this.font, rowWidth, this.palette.accent());
    }

    @Override
    protected void previewReleased() {
        AvelRuntimeManager.get().settingsPreview().clear();
    }

    @Override
    public void removed() {
        AvelRuntimeManager.get().settingsPreview().clear();
        AvelGpuSensors.stop();
        super.removed();
    }
}
