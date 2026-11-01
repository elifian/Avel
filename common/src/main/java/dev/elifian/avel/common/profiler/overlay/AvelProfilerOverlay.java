package dev.elifian.avel.common.profiler.overlay;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_THUMB;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_TRACK;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.gui.screen.AvelStyledScreen;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC < 26.3
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
//#endif

public final class AvelProfilerOverlay {
    private static final int MARGIN = 4;
    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 10;

    private static final int HUD_Z = 3000;
    private static final int ABOVE_CHAT_Z = 3200;
    private static final int NOT_INSPECTED = Integer.MIN_VALUE;
    private static final int SCROLL_BAR_WIDTH = 3;
    private static final int MIN_SCROLL_THUMB_HEIGHT = 4;
    private static final int SCROLL_BAR_HIT_WIDTH = 6;
    private static final int LEFT_BUTTON = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int TOOLTIP_GAP = 2;
    private static final int TOOLTIP_Z = 3400;
    private static final int TOOLTIP_TEXT_COLOR = 0xFFFFFFFF;
    private static final int BACKGROUND_COLOR = 0xA0000000;
    private static final int HOVER_COLOR = 0x40FFFFFF;
    private static final int FRAME_RATE_COLOR = 0xFFFFE080;
    private static final int RECORDING_COLOR = 0xFFFF3B30;
    private static final int RECORDING_DOT_SIZE = 4;
    private static final int RECORDING_SPACE = RECORDING_DOT_SIZE + PADDING;
    private static final long RECORDING_BLINK_MILLIS = 500L;
    private static final String FPS_FORMAT = "%.0f FPS";
    private static final String FRAME_TIME_FORMAT = "%.0f FPS  GPU %.1f ms  CPU %.1f ms";
    private static final String NO_GPU_TIME_FORMAT = "%.0f FPS  GPU -  CPU %.1f ms";
    private static final int NO_SAMPLES = -1;
//#if MC < 26.3
    private static final int NO_BACKGROUND = 0;
    private static final Matrix4f TEXT_MATRIX = new Matrix4f();
//#endif

    private static final AvelFrameRateMeter FRAME_RATE = new AvelFrameRateMeter();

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
        if (!isShown(minecraft)) return;
        beginLayer(graphics);
        Font font = minecraft.font;
        int top = MARGIN + AvelChlorideFpsOverlay.occupiedTopHeight(minecraft);
        if (!AvelRuntimeManager.get().setting(AvelConfig.PROFILER_OVERLAY)) {
            drawPanel(graphics, top, RECORDING_DOT_SIZE, LINE_HEIGHT - 2, HUD_Z);
            drawRecordingDot(graphics, MARGIN + PADDING, top + PADDING + 1, HUD_Z);
            endLayer(graphics);
            return;
        }
        int mode = AvelRuntimeManager.get().setting(AvelConfig.PROFILER_OVERLAY_MODE);
        AvelProfileReport report = mode == AvelConfig.DETAILED_PROFILER_OVERLAY ? AvelRuntimeManager.get().profiler().overlayReport() : null;
        if (report == null) {
            drawFrameRate(graphics, font, top, mode);
            return;
        }
        boolean isInspecting = minecraft.screen instanceof ChatScreen;
        int mouseX = mouseX(minecraft);
        int mouseY = mouseY(minecraft);
        boolean isHovered = isInspecting && isFullTreeLayout && isOverPanel(mouseX, mouseY, top);
        update(report, font, isInspecting, isHovered);
        if (!isInspecting) {
            drawTable(graphics, font, top, AvelProfilerTable.NO_ROW, HUD_Z);
            return;
        }
        inspectedTop = top;
        if (isDraggingScrollBar) {
            if (isLeftButtonHeld(minecraft)) dragScrollBar(mouseY, top);
            else isDraggingScrollBar = false;
        }
        boolean isRowHovered = isHovered && !isDraggingScrollBar && !isOverScrollBar(mouseX, mouseY, top);
        int hoveredRow = isRowHovered ? table.rowAt(mouseY - top - PADDING, firstRow) : AvelProfilerTable.NO_ROW;
        drawTable(graphics, font, top, hoveredRow, ABOVE_CHAT_Z);
        if (hoveredRow != AvelProfilerTable.NO_ROW) {
            drawTooltip(graphics, font, table.tooltip(hoveredRow, font), panelRight(table.width()) + TOOLTIP_GAP, top + table.rowY(hoveredRow, firstRow) - 1);
        }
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
        int column = table.headerColumnAt(x - MARGIN - PADDING, y - inspectedTop - PADDING);
        if (column != AvelProfilerTable.NO_COLUMN) {
            sortColumn = column == sortColumn ? AvelProfilerTable.TREE_ORDER : column;
            firstRow = 0;
            table = AvelProfilerTable.layOut(shownReport, Minecraft.getInstance().font, true, sortColumn);
        }
        return true;
    }

    private static boolean isOverScrollBar(int mouseX, int mouseY, int top) {
        return hasScrollBar() && mouseX >= panelRight(table.width()) - SCROLL_BAR_HIT_WIDTH && mouseY >= scrollTrackTop(top);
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

    private static boolean isShown(Minecraft minecraft) {
        boolean isHiddenByScreen = minecraft.screen != null && !(minecraft.screen instanceof ChatScreen);
        boolean isEnabled = AvelRuntimeManager.get().setting(AvelConfig.PROFILER_OVERLAY) || AvelRuntimeManager.get().profiler().isRecordingToFile();
        return !isHiddenByScreen && isEnabled && !minecraft.options.hideGui && !isDebugScreenShown(minecraft);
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
        return mouseX >= MARGIN && mouseX < panelRight(table.width()) && mouseY >= top && mouseY < top + table.height() + 2 * PADDING;
    }

    private static void drawTooltip(GuiGraphics graphics, Font font, List<FormattedCharSequence> lines, int x, int y) {
        int width = 0;
        for (FormattedCharSequence line : lines) width = Math.max(width, font.width(line));
        int panelWidth = width + 2 * PADDING;
        int panelHeight = lines.size() * LINE_HEIGHT + 2 * PADDING;
        int left = Math.max(0, Math.min(x, graphics.guiWidth() - panelWidth));
        int top = Math.max(0, Math.min(y, graphics.guiHeight() - panelHeight));
        beginLayer(graphics);
        fill(graphics, left, top, left + panelWidth, top + panelHeight, TOOLTIP_Z, BACKGROUND_COLOR);
        int lineTop = top + PADDING;
        for (FormattedCharSequence line : lines) {
            drawLine(graphics, font, line, left + PADDING, lineTop, TOOLTIP_TEXT_COLOR, TOOLTIP_Z);
            lineTop += LINE_HEIGHT;
        }
        endLayer(graphics);
    }

    private static void drawFrameRate(GuiGraphics graphics, Font font, int top, int mode) {
        if (FRAME_RATE.samples() == 0) {
            endLayer(graphics);
            return;
        }
        if (FRAME_RATE.samples() != frameRateTextSamples || mode != frameRateTextMode) {
            frameRateText = Component.literal(frameRateLine(mode)).getVisualOrderText();
            frameRateTextWidth = font.width(frameRateText);
            frameRateTextSamples = FRAME_RATE.samples();
            frameRateTextMode = mode;
        }
        FormattedCharSequence text = frameRateText;
        boolean isRecording = AvelRuntimeManager.get().profiler().isRecordingToFile();
        drawPanel(graphics, top, frameRateTextWidth + (isRecording ? RECORDING_SPACE : 0), LINE_HEIGHT - 1, HUD_Z);
        drawLine(graphics, font, text, MARGIN + PADDING, top + PADDING, FRAME_RATE_COLOR, HUD_Z);
        if (isRecording) drawRecordingDot(graphics, panelRight(frameRateTextWidth), top + PADDING + 1, HUD_Z);
        endLayer(graphics);
    }

    private static String frameRateLine(int mode) {
        if (mode == AvelConfig.FPS_PROFILER_OVERLAY) {
            return String.format(Locale.ROOT, FPS_FORMAT, FRAME_RATE.framesPerSecond());
        }
        if (Double.isNaN(FRAME_RATE.gpuMillis())) {
            return String.format(Locale.ROOT, NO_GPU_TIME_FORMAT, FRAME_RATE.framesPerSecond(), FRAME_RATE.cpuMillis());
        }
        return String.format(Locale.ROOT, FRAME_TIME_FORMAT, FRAME_RATE.framesPerSecond(), FRAME_RATE.gpuMillis(), FRAME_RATE.cpuMillis());
    }

    private static void drawTable(GuiGraphics graphics, Font font, int top, int hoveredRow, int z) {
        boolean isRecording = AvelRuntimeManager.get().profiler().isRecordingToFile();
        drawPanel(graphics, top, table.width() + (isRecording ? RECORDING_SPACE : 0), table.height(), z);
        int contentTop = top + PADDING;
        if (isRecording) drawRecordingDot(graphics, panelRight(table.width()), contentTop + 1, z);
        if (hoveredRow != AvelProfilerTable.NO_ROW) {
            int rowTop = contentTop + table.rowY(hoveredRow, firstRow) - 1;
            fill(graphics, MARGIN, rowTop, panelRight(table.width()), rowTop + table.rowHeight(), z, HOVER_COLOR);
        }
        if (hasScrollBar()) drawScrollBar(graphics, scrollTrackTop(top), z);
        drawTableText(graphics, font, contentTop, z);
    }

    private static void drawRecordingDot(GuiGraphics graphics, int left, int top, int z) {
        if (ChaosClock.millis() / RECORDING_BLINK_MILLIS % 2 == 0) {
            fill(graphics, left, top, left + RECORDING_DOT_SIZE, top + RECORDING_DOT_SIZE, z, RECORDING_COLOR);
        }
    }

    private static boolean hasScrollBar() {
        return table.rowCount() > table.visibleRowCount();
    }

    private static int scrollTrackTop(int top) {
        return top + PADDING + table.rowY(firstRow, firstRow) - 1;
    }

    private static int scrollTrackHeight() {
        return table.visibleRowCount() * table.rowHeight();
    }

    private static int scrollThumbHeight(int trackHeight) {
        return Math.max(MIN_SCROLL_THUMB_HEIGHT, trackHeight * table.visibleRowCount() / table.rowCount());
    }

    private static void drawScrollBar(GuiGraphics graphics, int trackTop, int z) {
        int right = panelRight(table.width());
        int left = right - SCROLL_BAR_WIDTH;
        int trackHeight = scrollTrackHeight();
        int thumbHeight = scrollThumbHeight(trackHeight);
        int thumbTop = trackTop + (trackHeight - thumbHeight) * firstRow / table.maxFirstRow();
        fill(graphics, left, trackTop, right, trackTop + trackHeight, z, AvelStyledScreen.color(SCROLL_TRACK));
        fill(graphics, left, thumbTop, right, thumbTop + thumbHeight, z, AvelStyledScreen.color(SCROLL_THUMB));
    }

    private static void drawPanel(GuiGraphics graphics, int top, int contentWidth, int contentHeight, int z) {
        fill(graphics, MARGIN, top, panelRight(contentWidth), top + contentHeight + 2 * PADDING, z, BACKGROUND_COLOR);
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

    private static void fill(GuiGraphics graphics, int left, int top, int right, int bottom, int z, int color) {
//#if MC >= 26.3
        //$$ graphics.fill(left, top, right, bottom, color);
//#else
        graphics.fill(left, top, right, bottom, z, color);
//#endif
    }

    private static int panelRight(int contentWidth) {
        return MARGIN + contentWidth + 2 * PADDING;
    }

//#if MC >= 26.3
    //$$ private static void drawTableText(GuiGraphics graphics, Font font, int contentTop, int z) {
        //$$ table.drawText(graphics, font, MARGIN + PADDING, contentTop, firstRow);
    //$$ }
//$$
    //$$ private static void drawLine(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color, int z) {
        //$$ graphics.drawString(font, text, x, y, color, false);
    //$$ }
//#else
    private static void drawTableText(GuiGraphics graphics, Font font, int contentTop, int z) {
        TEXT_MATRIX.set(graphics.pose().last().pose()).translate(0.0F, 0.0F, z);
        table.drawText(font, TEXT_MATRIX, graphics.bufferSource(), MARGIN + PADDING, contentTop, firstRow);
        graphics.flush();
    }

    private static void drawLine(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color, int z) {
        TEXT_MATRIX.set(graphics.pose().last().pose()).translate(0.0F, 0.0F, z);
        font.drawInBatch(text, x, y, color, false, TEXT_MATRIX, graphics.bufferSource(), Font.DisplayMode.NORMAL, NO_BACKGROUND, LightTexture.FULL_BRIGHT);
    }
//#endif
}
