package dev.elifian.chaoslumen.common.profiler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

final class LumenProfilerTable {
    static final int NO_ROW = -1;
    private static final int LINE_HEIGHT = 10;
    private static final int LINES_ABOVE_ROWS = 2;
    private static final int MAX_ROWS = 10;
    private static final int COMPACT_CHILD_ROWS = 3;
    private static final int MAX_NAME_WIDTH = 150;
    private static final int INDENT_WIDTH = 8;
    private static final int COLUMN_GAP = 6;
    private static final int TOOLTIP_WIDTH = 240;
    private static final int NO_SKIP = Integer.MAX_VALUE;
    private static final int NO_BACKGROUND = 0;
    private static final int TITLE_COLOR = 0xFFFFE080;
    private static final int HEADER_COLOR = 0xFFA0A0A0;
    private static final int GROUP_COLOR = 0xFF80D0FF;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final String TITLE_FORMAT = "%.0f FPS  world frame: GPU %s ms, CPU %.2f ms";
    private static final String[] HEADER = {"", "GPU ms", "CPU ms", "draws"};
    private static final int FIRST_ROW_TEXT = 1 + HEADER.length;
    private static final int[] NO_MIN_COLUMN_WIDTHS = new int[HEADER.length];
    private static final String TIMES_FORMAT = "GPU %s ms, CPU %.3f ms per frame";
    private static final String COUNTS_FORMAT = "%.1f runs, %.1f draws, %.1f state changes per frame";
    private static final String MILLIS_FORMAT = "%.2f";
    private static final String COUNT_FORMAT = "%.0f";
    private static final String NOT_MEASURED = "-";
    private static final String ELLIPSIS = "\u2026";

    private final List<LumenProfileReport.Row> rows;
    private final FormattedCharSequence[] texts;
    private final int[] textXs;
    private final int[] textYs;
    private final int[] textColors;
    private final int width;
    private final int[] columnWidths;
    private final List<List<FormattedCharSequence>> tooltips;

    private LumenProfilerTable(List<LumenProfileReport.Row> rows, int textCount, int width, int[] columnWidths) {
        this.rows = rows;
        this.texts = new FormattedCharSequence[textCount];
        this.textXs = new int[textCount];
        this.textYs = new int[textCount];
        this.textColors = new int[textCount];
        this.width = width;
        this.columnWidths = columnWidths;
        this.tooltips = new ArrayList<>(Collections.nCopies(rows.size(), null));
    }

    static LumenProfilerTable layOut(LumenProfileReport report, Font font, boolean isFullTree) {
        List<LumenProfileReport.Row> rows = isFullTree ? report.rows() : compacted(report.rows());
        return layOut(rows, title(report), font, NO_MIN_COLUMN_WIDTHS, 0);
    }

    LumenProfilerTable refreshed(LumenProfileReport report, Font font) {
        HashMap<String, LumenProfileReport.Row> latest = new HashMap<>(2 * report.rows().size());
        for (LumenProfileReport.Row row : report.rows()) {
            latest.put(row.label().scopeId(), row);
        }
        List<LumenProfileReport.Row> rows = new ArrayList<>(this.rows.size());
        for (LumenProfileReport.Row shown : this.rows) {
            LumenProfileReport.Row row = latest.get(shown.label().scopeId());
            rows.add(row == null ? idle(shown) : row.atDepth(shown.depth()));
        }
        return layOut(rows, title(report), font, this.columnWidths, this.width);
    }

    private static LumenProfilerTable layOut(List<LumenProfileReport.Row> rows, String title, Font font,
            int[] minColumnWidths, int minWidth) {
        String[][] lines = tableLines(rows, font);
        int[] indents = nameIndents(rows);
        int[] columnWidths = columnWidths(lines, indents, font, minColumnWidths);
        int[] columnEnds = columnEnds(columnWidths);
        int width = Math.max(minWidth, Math.max(font.width(title), columnEnds[HEADER.length - 1]));
        LumenProfilerTable table = new LumenProfilerTable(rows, 1 + lines.length * HEADER.length, width,
                columnWidths);
        table.place(0, title, 0, 0, TITLE_COLOR);
        int text = 1;
        for (int line = 0; line < lines.length; line++) {
            int y = (line + 1) * LINE_HEIGHT;
            int color = line == 0 ? HEADER_COLOR : rowColor(rows, line - 1);
            table.place(text++, lines[line][0], indents[line], y, color);
            for (int column = 1; column < HEADER.length; column++) {
                String cell = lines[line][column];
                table.place(text++, cell, columnEnds[column] - font.width(cell), y, color);
            }
        }
        return table;
    }

    int width() {
        return this.width;
    }

    int height() {
        return (visibleRowCount() + LINES_ABOVE_ROWS) * LINE_HEIGHT;
    }

    int rowCount() {
        return this.rows.size();
    }

    int visibleRowCount() {
        return Math.min(this.rows.size(), MAX_ROWS);
    }

    int maxFirstRow() {
        return this.rows.size() - visibleRowCount();
    }

    int rowY(int row, int firstRow) {
        return (row - firstRow + LINES_ABOVE_ROWS) * LINE_HEIGHT;
    }

    int rowHeight() {
        return LINE_HEIGHT;
    }

    int rowAt(int contentY, int firstRow) {
        int firstRowY = rowY(firstRow, firstRow) - 1;
        if (contentY < firstRowY) {
            return NO_ROW;
        }
        int visibleRow = (contentY - firstRowY) / LINE_HEIGHT;
        return visibleRow < visibleRowCount() ? firstRow + visibleRow : NO_ROW;
    }

    void drawText(Font font, Matrix4f matrix, MultiBufferSource buffers, int left, int top, int firstRow) {
        drawTexts(font, matrix, buffers, left, top, 0, FIRST_ROW_TEXT);
        int lastRow = firstRow + visibleRowCount();
        drawTexts(font, matrix, buffers, left, top - firstRow * LINE_HEIGHT,
                FIRST_ROW_TEXT + firstRow * HEADER.length, FIRST_ROW_TEXT + lastRow * HEADER.length);
    }

    List<FormattedCharSequence> tooltip(int row, Font font) {
        List<FormattedCharSequence> lines = this.tooltips.get(row);
        if (lines == null) {
            lines = tooltipLines(this.rows.get(row), font);
            this.tooltips.set(row, lines);
        }
        return lines;
    }

    private void drawTexts(Font font, Matrix4f matrix, MultiBufferSource buffers, int left, int top, int firstText,
            int endText) {
        for (int text = firstText; text < endText; text++) {
            font.drawInBatch(this.texts[text], left + this.textXs[text], top + this.textYs[text],
                    this.textColors[text], false, matrix, buffers, Font.DisplayMode.NORMAL, NO_BACKGROUND,
                    LightTexture.FULL_BRIGHT);
        }
    }

    private void place(int text, String content, int x, int y, int color) {
        this.texts[text] = Component.literal(content).getVisualOrderText();
        this.textXs[text] = x;
        this.textYs[text] = y;
        this.textColors[text] = color;
    }

    private static LumenProfileReport.Row idle(LumenProfileReport.Row row) {
        return new LumenProfileReport.Row(row.label(), row.hasGpuTime() ? 0.0 : Double.NaN, 0.0, 0.0, 0.0, 0.0,
                row.scope(), row.depth());
    }

    private static List<LumenProfileReport.Row> compacted(List<LumenProfileReport.Row> tree) {
        List<LumenProfileReport.Row> shown = new ArrayList<>(MAX_ROWS);
        int[] childCounts = new int[tree.size() + 2];
        int skipDeeperThan = NO_SKIP;
        for (LumenProfileReport.Row row : tree) {
            int depth = row.depth();
            if (depth > skipDeeperThan) {
                continue;
            }
            skipDeeperThan = NO_SKIP;
            if (depth > 0 && childCounts[depth]++ >= COMPACT_CHILD_ROWS) {
                skipDeeperThan = depth;
                continue;
            }
            shown.add(row);
            childCounts[depth + 1] = 0;
            if (shown.size() == MAX_ROWS) {
                break;
            }
        }
        return shown;
    }

    private static String[][] tableLines(List<LumenProfileReport.Row> rows, Font font) {
        Language language = Language.getInstance();
        String[][] lines = new String[rows.size() + 1][];
        lines[0] = HEADER;
        for (int row = 0; row < rows.size(); row++) {
            LumenProfileReport.Row shownRow = rows.get(row);
            String name = translatedName(language, shownRow.label());
            lines[row + 1] = new String[] {truncated(font, name, shownRow.depth() * INDENT_WIDTH),
                    gpuText(shownRow), format(MILLIS_FORMAT, shownRow.cpuMillis()),
                    format(COUNT_FORMAT, shownRow.draws())};
        }
        return lines;
    }

    private static int[] nameIndents(List<LumenProfileReport.Row> rows) {
        int[] indents = new int[rows.size() + 1];
        for (int row = 0; row < rows.size(); row++) {
            indents[row + 1] = rows.get(row).depth() * INDENT_WIDTH;
        }
        return indents;
    }

    private static int[] columnEnds(int[] columnWidths) {
        int[] ends = columnWidths.clone();
        for (int column = 1; column < HEADER.length; column++) {
            ends[column] += ends[column - 1] + COLUMN_GAP;
        }
        return ends;
    }

    private static int[] columnWidths(String[][] lines, int[] indents, Font font, int[] minWidths) {
        int[] widths = minWidths.clone();
        for (int line = 0; line < lines.length; line++) {
            widths[0] = Math.max(widths[0], indents[line] + font.width(lines[line][0]));
            for (int column = 1; column < HEADER.length; column++) {
                widths[column] = Math.max(widths[column], font.width(lines[line][column]));
            }
        }
        return widths;
    }

    private static String title(LumenProfileReport report) {
        LumenProfileReport.Row frame = report.frame();
        return String.format(Locale.ROOT, TITLE_FORMAT, report.framesPerSecond(), gpuText(frame),
                frame.cpuMillis());
    }

    private static int rowColor(List<LumenProfileReport.Row> rows, int row) {
        boolean hasChildren = row + 1 < rows.size() && rows.get(row + 1).depth() > rows.get(row).depth();
        return hasChildren ? GROUP_COLOR : TEXT_COLOR;
    }

    private static List<FormattedCharSequence> tooltipLines(LumenProfileReport.Row row, Font font) {
        Language language = Language.getInstance();
        LumenProfileLabel label = row.label();
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.addAll(font.split(Component.literal(translatedName(language, label)).withStyle(ChatFormatting.YELLOW),
                TOOLTIP_WIDTH));
        lines.add(Component.literal(label.scopeId()).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        lines.add(Component.literal(String.format(Locale.ROOT, TIMES_FORMAT, row.formattedGpuMillis(),
                row.cpuMillis())).getVisualOrderText());
        lines.add(Component.literal(String.format(Locale.ROOT, COUNTS_FORMAT, row.runs(), row.draws(),
                row.stateChanges())).getVisualOrderText());
        String help = language.getOrDefault(label.helpTranslationKey(), label.englishHelp());
        if (!help.isEmpty()) {
            lines.addAll(font.split(Component.literal(help).withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        }
        return List.copyOf(lines);
    }

    private static String translatedName(Language language, LumenProfileLabel label) {
        return label.readable(language.getOrDefault(label.translationKey(), label.englishTemplate()));
    }

    private static String truncated(Font font, String name, int indent) {
        int maxWidth = MAX_NAME_WIDTH - indent;
        if (font.width(name) <= maxWidth) {
            return name;
        }
        return font.plainSubstrByWidth(name, maxWidth - font.width(ELLIPSIS)).stripTrailing() + ELLIPSIS;
    }

    private static String gpuText(LumenProfileReport.Row row) {
        return row.hasGpuTime() ? format(MILLIS_FORMAT, row.gpuMillis()) : NOT_MEASURED;
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }
}
