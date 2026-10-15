package dev.elifian.chaoslumen.common.profiler.overlay;

import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.profiler.record.LumenProfileReport;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class LumenProfilerOverlay {
    private static final int MARGIN = 4;
    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 10;

    private static final int HUD_Z = 3000;
    private static final int ABOVE_CHAT_Z = 3200;
    private static final int NO_BACKGROUND = 0;
    private static final int UNMEASURED = -1;
    private static final int NOT_INSPECTED = Integer.MIN_VALUE;
    private static final int SCROLL_BAR_WIDTH = 2;
    private static final int MIN_SCROLL_THUMB_HEIGHT = 4;
    private static final int SCROLL_BAR_HIT_WIDTH = 6;
    private static final int LEFT_BUTTON = GLFW.GLFW_MOUSE_BUTTON_LEFT;
    private static final int TOOLTIP_GAP = 2;
    private static final int TOOLTIP_Z = 3400;
    private static final int TOOLTIP_TEXT_COLOR = 0xFFFFFFFF;
    private static final int BACKGROUND_COLOR = 0xA0000000;
    private static final int HOVER_COLOR = 0x40FFFFFF;
    private static final int SCROLL_TRACK_COLOR = 0x30FFFFFF;
    private static final int SCROLL_THUMB_COLOR = 0xA0FFFFFF;
    private static final int WAITING_COLOR = 0xFFFFE080;
    private static final int RECORDING_COLOR = 0xFFFF3B30;
    private static final int RECORDING_DOT_SIZE = 4;
    private static final int RECORDING_SPACE = RECORDING_DOT_SIZE + PADDING;
    private static final long RECORDING_BLINK_MILLIS = 500L;
    private static final FormattedCharSequence WAITING_TEXT =
            Component.literal("ChaosLumen profiler: waiting for shader pack frames").getVisualOrderText();
    private static final Matrix4f TEXT_MATRIX = new Matrix4f();

    private static int waitingTextWidth = UNMEASURED;
    private static LumenProfileReport shownReport;
    private static LumenProfilerTable table;
    private static boolean isFullTreeLayout;
    private static boolean isOrderStale;
    private static int firstRow;
    private static int sortColumn = LumenProfilerTable.TREE_ORDER;
    private static boolean isDraggingScrollBar;
    private static int inspectedTop = NOT_INSPECTED;

    private LumenProfilerOverlay() {
    }

    public static void draw(GuiGraphics graphics) {
        inspectedTop = NOT_INSPECTED;
        Minecraft minecraft = Minecraft.getInstance();
        if (!isShown(minecraft)) {
            return;
        }
        Font font = minecraft.font;
        int top = MARGIN + LumenChlorideFpsOverlay.occupiedTopHeight(minecraft);
        if (!LumenRuntimeManager.get().setting(LumenConfig.PROFILER_OVERLAY)) {
            drawPanel(graphics, top, RECORDING_DOT_SIZE, LINE_HEIGHT - 2, HUD_Z);
            drawRecordingDot(graphics, MARGIN + PADDING, top + PADDING + 1, HUD_Z);
            graphics.flush();
            return;
        }
        LumenProfileReport report = LumenRuntimeManager.get().profiler().overlayReport();
        if (report == null) {
            drawWaitingText(graphics, font, top);
            return;
        }
        boolean isInspecting = minecraft.screen instanceof ChatScreen;
        int mouseX = mouseX(minecraft);
        int mouseY = mouseY(minecraft);
        boolean isHovered = isInspecting && isFullTreeLayout && isOverPanel(mouseX, mouseY, top);
        update(report, font, isInspecting, isHovered);
        if (!isInspecting) {
            drawTable(graphics, font, top, LumenProfilerTable.NO_ROW, HUD_Z);
            return;
        }
        inspectedTop = top;
        if (isDraggingScrollBar) {
            if (GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), LEFT_BUTTON) == GLFW.GLFW_PRESS) {
                dragScrollBar(mouseY, top);
            } else {
                isDraggingScrollBar = false;
            }
        }
        boolean isRowHovered = isHovered && !isDraggingScrollBar && !isOverScrollBar(mouseX, mouseY, top);
        int hoveredRow = isRowHovered ? table.rowAt(mouseY - top - PADDING, firstRow) : LumenProfilerTable.NO_ROW;
        drawTable(graphics, font, top, hoveredRow, ABOVE_CHAT_Z);
        if (hoveredRow != LumenProfilerTable.NO_ROW) {
            drawTooltip(graphics, font, table.tooltip(hoveredRow, font), panelRight(table.width()) + TOOLTIP_GAP,
                    top + table.rowY(hoveredRow, firstRow) - 1);
        }
    }

    public static boolean scroll(double mouseX, double mouseY, double amount) {
        if (inspectedTop == NOT_INSPECTED || amount == 0.0
                || !isOverPanel((int) mouseX, (int) mouseY, inspectedTop)) {
            return false;
        }
        firstRow = Mth.clamp(amount > 0.0 ? firstRow - 1 : firstRow + 1, 0, table.maxFirstRow());
        return true;
    }

    public static boolean click(double mouseX, double mouseY, int button) {
        if (inspectedTop == NOT_INSPECTED || button != LEFT_BUTTON
                || !isOverPanel((int) mouseX, (int) mouseY, inspectedTop)) {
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
        if (column != LumenProfilerTable.NO_COLUMN) {
            sortColumn = column == sortColumn ? LumenProfilerTable.TREE_ORDER : column;
            firstRow = 0;
            table = LumenProfilerTable.layOut(shownReport, Minecraft.getInstance().font, true, sortColumn);
        }
        return true;
    }

    private static boolean isOverScrollBar(int mouseX, int mouseY, int top) {
        return hasScrollBar() && mouseX >= panelRight(table.width()) - SCROLL_BAR_HIT_WIDTH
                && mouseY >= scrollTrackTop(top);
    }

    private static void dragScrollBar(int mouseY, int top) {
        int trackHeight = scrollTrackHeight();
        int thumbHeight = scrollThumbHeight(trackHeight);
        int offset = mouseY - scrollTrackTop(top) - thumbHeight / 2;
        int span = Math.max(1, trackHeight - thumbHeight);
        firstRow = Mth.clamp(Math.round((float) offset * table.maxFirstRow() / span), 0, table.maxFirstRow());
    }

    private static void update(LumenProfileReport report, Font font, boolean isInspecting, boolean isHovered) {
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
            table = LumenProfilerTable.layOut(report, font, isInspecting, sortColumn);
            firstRow = Math.min(firstRow, table.maxFirstRow());
        }
    }

    private static boolean isShown(Minecraft minecraft) {
        boolean isHiddenByScreen = minecraft.screen != null && !(minecraft.screen instanceof ChatScreen);
        boolean isEnabled = LumenRuntimeManager.get().setting(LumenConfig.PROFILER_OVERLAY)
                || LumenRuntimeManager.get().profiler().isRecordingToFile();
        return !isHiddenByScreen && isEnabled && !minecraft.options.hideGui
                && !isDebugScreenShown(minecraft);
    }

    private static boolean isDebugScreenShown(Minecraft minecraft) {
//#if MC >= 1.21.1
        return minecraft.getDebugOverlay().showDebugScreen();
//#else
        //$$ return minecraft.options.renderDebug;
//#endif
    }

    private static int mouseX(Minecraft minecraft) {
        return (int) (minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth()
                / minecraft.getWindow().getScreenWidth());
    }

    private static int mouseY(Minecraft minecraft) {
        return (int) (minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight()
                / minecraft.getWindow().getScreenHeight());
    }

    private static boolean isOverPanel(int mouseX, int mouseY, int top) {
        return mouseX >= MARGIN && mouseX < panelRight(table.width()) && mouseY >= top
                && mouseY < top + table.height() + 2 * PADDING;
    }

    private static void drawTooltip(GuiGraphics graphics, Font font, List<FormattedCharSequence> lines, int x, int y) {
        int width = 0;
        for (FormattedCharSequence line : lines) {
            width = Math.max(width, font.width(line));
        }
        int panelWidth = width + 2 * PADDING;
        int panelHeight = lines.size() * LINE_HEIGHT + 2 * PADDING;
        int left = Math.max(0, Math.min(x, graphics.guiWidth() - panelWidth));
        int top = Math.max(0, Math.min(y, graphics.guiHeight() - panelHeight));
        graphics.fill(left, top, left + panelWidth, top + panelHeight, TOOLTIP_Z, BACKGROUND_COLOR);
        TEXT_MATRIX.set(graphics.pose().last().pose()).translate(0.0F, 0.0F, TOOLTIP_Z);
        int lineTop = top + PADDING;
        for (FormattedCharSequence line : lines) {
            font.drawInBatch(line, left + PADDING, lineTop, TOOLTIP_TEXT_COLOR, false, TEXT_MATRIX,
                    graphics.bufferSource(), Font.DisplayMode.NORMAL, NO_BACKGROUND, LightTexture.FULL_BRIGHT);
            lineTop += LINE_HEIGHT;
        }
        graphics.flush();
    }

    private static void drawWaitingText(GuiGraphics graphics, Font font, int top) {
        if (waitingTextWidth == UNMEASURED) {
            waitingTextWidth = font.width(WAITING_TEXT);
        }
        drawPanel(graphics, top, waitingTextWidth, LINE_HEIGHT, HUD_Z);
        TEXT_MATRIX.set(graphics.pose().last().pose()).translate(0.0F, 0.0F, HUD_Z);
        font.drawInBatch(WAITING_TEXT, MARGIN + PADDING, top + PADDING, WAITING_COLOR, false, TEXT_MATRIX,
                graphics.bufferSource(), Font.DisplayMode.NORMAL, NO_BACKGROUND, LightTexture.FULL_BRIGHT);
        graphics.flush();
    }

    private static void drawTable(GuiGraphics graphics, Font font, int top, int hoveredRow, int z) {
        boolean isRecording = LumenRuntimeManager.get().profiler().isRecordingToFile();
        drawPanel(graphics, top, table.width() + (isRecording ? RECORDING_SPACE : 0), table.height(), z);
        int contentTop = top + PADDING;
        if (isRecording) {
            drawRecordingDot(graphics, panelRight(table.width()), contentTop + 1, z);
        }
        if (hoveredRow != LumenProfilerTable.NO_ROW) {
            int rowTop = contentTop + table.rowY(hoveredRow, firstRow) - 1;
            graphics.fill(MARGIN, rowTop, panelRight(table.width()), rowTop + table.rowHeight(), z, HOVER_COLOR);
        }
        if (hasScrollBar()) {
            drawScrollBar(graphics, scrollTrackTop(top), z);
        }
        TEXT_MATRIX.set(graphics.pose().last().pose()).translate(0.0F, 0.0F, z);
        table.drawText(font, TEXT_MATRIX, graphics.bufferSource(), MARGIN + PADDING, contentTop, firstRow);
        graphics.flush();
    }

    private static void drawRecordingDot(GuiGraphics graphics, int left, int top, int z) {
        if (System.currentTimeMillis() / RECORDING_BLINK_MILLIS % 2 == 0) {
            graphics.fill(left, top, left + RECORDING_DOT_SIZE, top + RECORDING_DOT_SIZE, z, RECORDING_COLOR);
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
        graphics.fill(left, trackTop, right, trackTop + trackHeight, z, SCROLL_TRACK_COLOR);
        graphics.fill(left, thumbTop, right, thumbTop + thumbHeight, z, SCROLL_THUMB_COLOR);
    }

    private static void drawPanel(GuiGraphics graphics, int top, int contentWidth, int contentHeight, int z) {
        graphics.fill(MARGIN, top, panelRight(contentWidth), top + contentHeight + 2 * PADDING, z,
                BACKGROUND_COLOR);
    }

    private static int panelRight(int contentWidth) {
        return MARGIN + contentWidth + 2 * PADDING;
    }
}
