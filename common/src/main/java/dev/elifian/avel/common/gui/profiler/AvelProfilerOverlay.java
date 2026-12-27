package dev.elifian.avel.common.gui.profiler;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_THUMB;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_TRACK;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.ACCENT;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.HEADER_HEIGHT;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.HEADER_TEXT_Y;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.MUTED_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.PADDING;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.PANEL_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.TEXT_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.colored;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.fill;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.text;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.gui.screen.AvelStyledScreen;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.core.screen.ChaosTooltips;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC < 26.3
import org.lwjgl.glfw.GLFW;
//#endif

public final class AvelProfilerOverlay {
    private static final int MARGIN = 4;

    private static final int NOT_INSPECTED = Integer.MIN_VALUE;
    private static final int SCROLL_BAR_WIDTH = 3;
    private static final int MIN_SCROLL_THUMB_HEIGHT = 4;
    private static final int SCROLL_BAR_HIT_WIDTH = 6;
    private static final int LEFT_BUTTON = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int TOOLTIP_GAP = 2;
    private static final int TOOLTIP_Z = 3400;
    private static final String FPS_FORMAT = "%.0f FPS";
    private static final String MILLIS_FORMAT = "%.1f";
    private static final String MILLIS_KEY = "avel.profiler.millis";
    private static final String NOT_MEASURED = "-";
    private static final int NO_SAMPLES = -1;

    private static final AvelFrameRateMeter FRAME_RATE = new AvelFrameRateMeter();
    private static final AvelRecordingStrip RECORDING_STRIP = new AvelRecordingStrip();

    private static FormattedCharSequence frameRateText;
    private static int frameRateTextWidth;
    private static int frameRateTextSamples = NO_SAMPLES;
    private static int frameRateTextMode;
    private static AvelProfileReport shownReport;
    private static AvelProfilerTable table;
    private static boolean isFullTreeLayout;
    private static boolean isOrderStale;
    private static int firstRow;
    private static int sortColumn = AvelProfilerTable.TREE_ORDER;
    private static boolean isDraggingScrollBar;
    private static int inspectedTop = NOT_INSPECTED;

    private AvelProfilerOverlay() {
    }

    public static void beginFrame() {
        AvelRuntimeManager runtime = AvelRuntimeManager.get();
        FRAME_RATE.beginFrame(runtime.setting(AvelConfig.PROFILER_OVERLAY) && runtime.setting(AvelConfig.PROFILER_OVERLAY_MODE) != AvelConfig.FPS_PROFILER_OVERLAY);
    }

    public static void endFrame() {
        FRAME_RATE.endFrame();
    }

    public static void draw(GuiGraphics graphics) {
        inspectedTop = NOT_INSPECTED;
        Minecraft minecraft = Minecraft.getInstance();
        if (isHidden(minecraft)) return;
        AvelRuntimeManager runtime = AvelRuntimeManager.get();
        Font font = minecraft.font;
        boolean hasPanel = runtime.setting(AvelConfig.PROFILER_OVERLAY);
        boolean hasStrip = RECORDING_STRIP.update(runtime.profiler().recordingStatus(), font);
        if (!hasPanel && !hasStrip) return;
        beginLayer(graphics);
        int top = MARGIN + AvelChlorideFpsOverlay.occupiedTopHeight(minecraft);
        int mode = runtime.setting(AvelConfig.PROFILER_OVERLAY_MODE);
        AvelProfileReport report = hasPanel && mode == AvelConfig.DETAILED_PROFILER_OVERLAY ? runtime.profiler().overlayReport() : null;
        if (report != null) drawDetailed(graphics, minecraft, report, top, hasStrip);
        else if (hasPanel && FRAME_RATE.samples() > 0) drawFrameRate(graphics, font, top, mode, hasStrip);
        else if (hasStrip) RECORDING_STRIP.draw(graphics, font, MARGIN, top, RECORDING_STRIP.minWidth());
        endLayer(graphics);
    }

    public static boolean scroll(double mouseX, double mouseY, double amount) {
        if (inspectedTop == NOT_INSPECTED || amount == 0.0 || !isOverPanel((int) mouseX, (int) mouseY, inspectedTop)) {
            return false;
        }
        firstRow = Mth.clamp(amount > 0.0 ? firstRow - 1 : firstRow + 1, 0, table.maxFirstRow());
        return true;
    }

    public static boolean click(double mouseX, double mouseY, int button) {
        if (inspectedTop == NOT_INSPECTED || button != LEFT_BUTTON || !isOverPanel((int) mouseX, (int) mouseY, inspectedTop)) {
            return false;
        }
        int x = (int) mouseX;
        int y = (int) mouseY;
        if (isOverScrollBar(x, y, inspectedTop)) {
            isDraggingScrollBar = true;
            dragScrollBar(y, inspectedTop);
            return true;
        }
        int column = table.headerColumnAt(x - MARGIN, y - inspectedTop);
        if (column != AvelProfilerTable.NO_COLUMN) {
            sortColumn = column == sortColumn ? AvelProfilerTable.TREE_ORDER : column;
            firstRow = 0;
            table = AvelProfilerTable.layOut(shownReport, Minecraft.getInstance().font, true, sortColumn);
        }
        return true;
    }

    private static boolean isOverScrollBar(int mouseX, int mouseY, int top) {
        return hasScrollBar() && mouseX >= tableRight() - SCROLL_BAR_HIT_WIDTH && mouseY >= scrollTrackTop(top);
    }

    private static void dragScrollBar(int mouseY, int top) {
        int trackHeight = scrollTrackHeight();
        int thumbHeight = scrollThumbHeight(trackHeight);
        int offset = mouseY - scrollTrackTop(top) - thumbHeight / 2;
        int span = Math.max(1, trackHeight - thumbHeight);
        firstRow = Mth.clamp(Math.round((float) offset * table.maxFirstRow() / span), 0, table.maxFirstRow());
    }

    private static void update(AvelProfileReport report, Font font, boolean isInspecting, boolean isHovered) {
        if (isHovered) {
            if (report != shownReport) {
                shownReport = report;
                table = table.refreshed(report, font);
                isOrderStale = true;
            }
            return;
        }
        if (report != shownReport || isInspecting != isFullTreeLayout || isOrderStale) {
            shownReport = report;
            isFullTreeLayout = isInspecting;
            isOrderStale = false;
            table = AvelProfilerTable.layOut(report, font, isInspecting, sortColumn);
            firstRow = Math.min(firstRow, table.maxFirstRow());
        }
    }

    private static boolean isHidden(Minecraft minecraft) {
        return minecraft.getOverlay() != null || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen) || minecraft.options.hideGui || isDebugScreenShown(minecraft);
    }

    private static boolean isDebugScreenShown(Minecraft minecraft) {
//#if MC >= 1.21.1
        return minecraft.getDebugOverlay().showDebugScreen();
//#else
        //$$ return minecraft.options.renderDebug;
//#endif
    }

    private static int mouseX(Minecraft minecraft) {
        return (int) (minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth() / minecraft.getWindow().getScreenWidth());
    }

    private static int mouseY(Minecraft minecraft) {
        return (int) (minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight() / minecraft.getWindow().getScreenHeight());
    }

    private static boolean isOverPanel(int mouseX, int mouseY, int top) {
        return mouseX >= MARGIN && mouseX < tableRight() && mouseY >= top && mouseY < top + table.height();
    }

    private static void drawDetailed(GuiGraphics graphics, Minecraft minecraft, AvelProfileReport report, int top, boolean hasStrip) {
        Font font = minecraft.font;
        boolean isInspecting = minecraft.screen instanceof ChatScreen;
        int mouseX = mouseX(minecraft);
        int mouseY = mouseY(minecraft);
        boolean isHovered = isInspecting && isFullTreeLayout && isOverPanel(mouseX, mouseY, top);
        update(report, font, isInspecting, isHovered);
        if (!isInspecting) {
            drawTable(graphics, font, top, AvelProfilerTable.NO_ROW, hasStrip);
            return;
        }
        inspectedTop = top;
        if (isDraggingScrollBar) {
            if (isLeftButtonHeld(minecraft)) dragScrollBar(mouseY, top);
            else isDraggingScrollBar = false;
        }
        boolean isRowHovered = isHovered && !isDraggingScrollBar && !isOverScrollBar(mouseX, mouseY, top);
        int hoveredRow = isRowHovered ? table.rowAt(mouseY - top, firstRow) : AvelProfilerTable.NO_ROW;
        drawTable(graphics, font, top, hoveredRow, hasStrip);
        if (hoveredRow == AvelProfilerTable.NO_ROW) return;
        endLayer(graphics);
        ChaosTooltips.draw(graphics, font, AvelStyledScreen.PALETTE, table.tooltip(hoveredRow, font), tableRight() + TOOLTIP_GAP, top + table.rowY(hoveredRow, firstRow), TOOLTIP_Z);
    }

    private static void drawFrameRate(GuiGraphics graphics, Font font, int top, int mode, boolean hasStrip) {
        if (FRAME_RATE.samples() != frameRateTextSamples || mode != frameRateTextMode) {
            frameRateText = frameRateLine(mode).getVisualOrderText();
            frameRateTextWidth = font.width(frameRateText);
            frameRateTextSamples = FRAME_RATE.samples();
            frameRateTextMode = mode;
        }
        int width = frameRateTextWidth + 2 * PADDING;
        if (hasStrip) width = Math.max(width, RECORDING_STRIP.minWidth());
        fill(graphics, MARGIN, top, MARGIN + width, top + HEADER_HEIGHT, PANEL_COLOR);
        text(graphics, font, frameRateText, MARGIN + PADDING, top + HEADER_TEXT_Y, MUTED_COLOR);
        if (hasStrip) RECORDING_STRIP.draw(graphics, font, MARGIN, top + HEADER_HEIGHT, width);
    }

    private static MutableComponent frameRateLine(int mode) {
        MutableComponent line = Component.empty().append(colored(Component.literal(String.format(Locale.ROOT, FPS_FORMAT, FRAME_RATE.framesPerSecond())), ACCENT));
        if (mode == AvelConfig.FPS_PROFILER_OVERLAY) return line;
        return line.append("  GPU ").append(millis(FRAME_RATE.gpuMillis())).append("  CPU ").append(millis(FRAME_RATE.cpuMillis()));
    }

    private static MutableComponent millis(double value) {
        if (Double.isNaN(value)) return Component.literal(NOT_MEASURED);
        return colored(Component.translatable(MILLIS_KEY, String.format(Locale.ROOT, MILLIS_FORMAT, value)), TEXT_COLOR);
    }

    private static void drawTable(GuiGraphics graphics, Font font, int top, int hoveredRow, boolean hasStrip) {
        table.draw(graphics, font, MARGIN, top, firstRow, hoveredRow);
        if (hasScrollBar()) drawScrollBar(graphics, scrollTrackTop(top));
        if (hasStrip) RECORDING_STRIP.draw(graphics, font, MARGIN, top + table.height(), table.width());
    }

    private static boolean hasScrollBar() {
        return table.rowCount() > table.visibleRowCount();
    }

    private static int scrollTrackTop(int top) {
        return top + table.rowsTop();
    }

    private static int scrollTrackHeight() {
        return table.height() - table.rowsTop();
    }

    private static int scrollThumbHeight(int trackHeight) {
        return Math.max(MIN_SCROLL_THUMB_HEIGHT, trackHeight * table.visibleRowCount() / table.rowCount());
    }

    private static void drawScrollBar(GuiGraphics graphics, int trackTop) {
        int right = tableRight();
        int left = right - SCROLL_BAR_WIDTH;
        int trackHeight = scrollTrackHeight();
        int thumbHeight = scrollThumbHeight(trackHeight);
        int thumbTop = trackTop + (trackHeight - thumbHeight) * firstRow / table.maxFirstRow();
        fill(graphics, left, trackTop, right, trackTop + trackHeight, AvelStyledScreen.color(SCROLL_TRACK));
        fill(graphics, left, thumbTop, right, thumbTop + thumbHeight, AvelStyledScreen.color(SCROLL_THUMB));
    }

    private static void beginLayer(GuiGraphics graphics) {
        //#if MC >= 26.3
        //$$ graphics.nextStratum();
        //#endif
    }

    private static void endLayer(GuiGraphics graphics) {
        //#if MC < 26.3
        graphics.flush();
        //#endif
    }

    private static boolean isLeftButtonHeld(Minecraft minecraft) {
        //#if MC >= 26.3
        //$$ return minecraft.mouseHandler.isLeftPressed();
        //#else
        return GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), LEFT_BUTTON) == GLFW.GLFW_PRESS;
        //#endif
    }

    private static int tableRight() {
        return MARGIN + table.width();
    }
}
