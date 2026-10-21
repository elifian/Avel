package dev.elifian.avel.common.profiler.overlay;

import dev.elifian.avel.common.profiler.AvelProfileLabel;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
//#if MC >= 26.3
//$$ import net.minecraft.client.gui.GuiGraphics;
//#endif
//#if MC < 26.3
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
//#endif
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
//#if MC < 26.3
import org.joml.Matrix4f;
//#endif

final class AvelProfilerTable {
    static final int NO_ROW = -1;
    static final int TREE_ORDER = 0;
    static final int NO_COLUMN = -1;
    private static final int LINE_HEIGHT = 10;
    private static final int LINES_ABOVE_ROWS = 2;
    private static final int MAX_ROWS = 10;
    private static final int COMPACT_CHILD_ROWS = 3;
    private static final int MAX_NAME_WIDTH = 150;
    private static final int INDENT_WIDTH = 8;
    private static final int COLUMN_GAP = 6;
    private static final int TOOLTIP_WIDTH = 240;
    private static final int NO_SKIP = Integer.MAX_VALUE;
//#if MC < 26.3
    private static final int NO_BACKGROUND = 0;
//#endif
    private static final int TITLE_COLOR = 0xFFFFE080;
    private static final int HEADER_COLOR = 0xFFA0A0A0;
    private static final int GROUP_COLOR = 0xFF80D0FF;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final String FPS_FORMAT = "%.0f FPS";
    private static final String[] HEADER = {"", "GPU ms", "CPU ms", "draws"};
    private static final int LINES_ABOVE_ROW_LINES = 2;
    private static final int FIRST_ROW_TEXT = LINES_ABOVE_ROW_LINES * HEADER.length;
    private static final int[] NO_MIN_COLUMN_WIDTHS = new int[HEADER.length];
    private static final String TIMES_FORMAT = "GPU %s ms, CPU %.3f ms per frame";
    private static final String COUNTS_FORMAT = "%.1f runs, %.1f draws, %.1f state changes per frame";
    private static final String MILLIS_FORMAT = "%.2f";
    private static final String COUNT_FORMAT = "%.0f";
    private static final String NOT_MEASURED = "-";
    private static final String ELLIPSIS = "\u2026";
    private static final String SORTED_MARK = " \u25BC";
    private static final double UNMEASURED_SORT_KEY = -1.0;

    private final List<AvelProfileReport.Row> rows;
    private final FormattedCharSequence[] texts;
    private final int[] textXs;
    private final int[] textYs;
    private final int[] textColors;
    private final int width;
    private final int[] columnWidths;
    private final int sortColumn;
    private final List<List<FormattedCharSequence>> tooltips;

    private AvelProfilerTable(List<AvelProfileReport.Row> rows, int textCount, int width, int[] columnWidths, int sortColumn) {
        this.rows = rows;
        this.texts = new FormattedCharSequence[textCount];
        this.textXs = new int[textCount];
        this.textYs = new int[textCount];
        this.textColors = new int[textCount];
        this.width = width;
        this.columnWidths = columnWidths;
        this.sortColumn = sortColumn;
        this.tooltips = new ArrayList<>(Collections.nCopies(rows.size(), null));
    }

    static AvelProfilerTable layOut(AvelProfileReport report, Font font, boolean isFullTree, int sortColumn) {
        List<AvelProfileReport.Row> tree = sorted(report.rows(), sortColumn);
        List<AvelProfileReport.Row> rows = isFullTree ? tree : compacted(tree);
        return layOut(rows, report, font, NO_MIN_COLUMN_WIDTHS, 0, sortColumn);
    }

    AvelProfilerTable refreshed(AvelProfileReport report, Font font) {
        HashMap<String, AvelProfileReport.Row> latest = new HashMap<>(2 * report.rows().size());
        for (AvelProfileReport.Row row : report.rows()) {
            latest.put(row.label().scopeId(), row);
        }
        List<AvelProfileReport.Row> rows = new ArrayList<>(this.rows.size());
        for (AvelProfileReport.Row shown : this.rows) {
            AvelProfileReport.Row row = latest.get(shown.label().scopeId());
            rows.add(row == null ? idle(shown) : row.atDepth(shown.depth()));
        }
        return layOut(rows, report, font, this.columnWidths, this.width, this.sortColumn);
    }

    private static AvelProfilerTable layOut(List<AvelProfileReport.Row> rows, AvelProfileReport report, Font font, int[] minColumnWidths, int minWidth, int sortColumn) {
        String[][] lines = tableLines(rows, report, font, sortColumn);
        int[] indents = nameIndents(rows);
        int[] columnWidths = columnWidths(lines, indents, font, minColumnWidths);
        int[] columnEnds = columnEnds(columnWidths);
        int width = Math.max(minWidth, columnEnds[HEADER.length - 1]);
        AvelProfilerTable table = new AvelProfilerTable(rows, lines.length * HEADER.length, width, columnWidths, sortColumn);
        int text = 0;
        for (int line = 0; line < lines.length; line++) {
            int y = line * LINE_HEIGHT;
            int color = line == 0 ? HEADER_COLOR : line == 1 ? TITLE_COLOR : rowColor(rows, line - LINES_ABOVE_ROW_LINES);
            table.place(text++, lines[line][0], indents[line], y, line == 0 ? TITLE_COLOR : color);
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
        if (contentY < firstRowY) return NO_ROW;
        int visibleRow = (contentY - firstRowY) / LINE_HEIGHT;
        return visibleRow < visibleRowCount() ? firstRow + visibleRow : NO_ROW;
    }

    int headerColumnAt(int contentX, int contentY) {
        if (contentX < 0 || contentY < 0 || contentY >= LINE_HEIGHT) return NO_COLUMN;
        int[] ends = columnEnds(this.columnWidths);
        for (int column = 0; column < HEADER.length; column++) {
            if (contentX < ends[column] + COLUMN_GAP / 2) return column;
        }
        return NO_COLUMN;
    }

//#if MC >= 26.3
    //$$ void drawText(GuiGraphics graphics, Font font, int left, int top, int firstRow) {
        //$$ drawTexts(graphics, font, left, top, 0, FIRST_ROW_TEXT);
        //$$ int lastRow = firstRow + visibleRowCount();
        //$$ drawTexts(graphics, font, left, top - firstRow * LINE_HEIGHT, FIRST_ROW_TEXT + firstRow * HEADER.length, FIRST_ROW_TEXT + lastRow * HEADER.length);
    //$$ }
//#else
    void drawText(Font font, Matrix4f matrix, MultiBufferSource buffers, int left, int top, int firstRow) {
        drawTexts(font, matrix, buffers, left, top, 0, FIRST_ROW_TEXT);
        int lastRow = firstRow + visibleRowCount();
        drawTexts(font, matrix, buffers, left, top - firstRow * LINE_HEIGHT, FIRST_ROW_TEXT + firstRow * HEADER.length, FIRST_ROW_TEXT + lastRow * HEADER.length);
    }
//#endif

    List<FormattedCharSequence> tooltip(int row, Font font) {
        List<FormattedCharSequence> lines = this.tooltips.get(row);
        if (lines == null) {
            lines = tooltipLines(this.rows.get(row), font);
            this.tooltips.set(row, lines);
        }
        return lines;
    }

//#if MC >= 26.3
    //$$ private void drawTexts(GuiGraphics graphics, Font font, int left, int top, int firstText, int endText) {
        //$$ for (int text = firstText; text < endText; text++) {
            //$$ graphics.drawString(font, this.texts[text], left + this.textXs[text], top + this.textYs[text], this.textColors[text], false);
        //$$ }
    //$$ }
//#else
    private void drawTexts(Font font, Matrix4f matrix, MultiBufferSource buffers, int left, int top, int firstText, int endText) {
        for (int text = firstText; text < endText; text++) {
            font.drawInBatch(this.texts[text], left + this.textXs[text], top + this.textYs[text], this.textColors[text], false, matrix, buffers, Font.DisplayMode.NORMAL, NO_BACKGROUND, LightTexture.FULL_BRIGHT);
        }
    }
//#endif

    private void place(int text, String content, int x, int y, int color) {
        this.texts[text] = Component.literal(content).getVisualOrderText();
        this.textXs[text] = x;
        this.textYs[text] = y;
        this.textColors[text] = color;
    }

    private static AvelProfileReport.Row idle(AvelProfileReport.Row row) {
        return new AvelProfileReport.Row(row.label(), row.hasGpuTime() ? 0.0 : Double.NaN, 0.0, 0.0, 0.0, 0.0, row.scope(), row.depth());
    }

    private static List<AvelProfileReport.Row> sorted(List<AvelProfileReport.Row> tree, int sortColumn) {
        if (sortColumn == TREE_ORDER) {
            return tree;
        }
        Comparator<AvelProfileReport.Row> order = Comparator.comparingDouble((AvelProfileReport.Row row) -> sortKey(row, sortColumn)).reversed();
        List<AvelProfileReport.Row> sorted = new ArrayList<>(tree.size());
        appendSortedSiblings(tree, 0, tree.size(), order, sorted);
        return sorted;
    }

    private static void appendSortedSiblings(List<AvelProfileReport.Row> tree, int from, int to, Comparator<AvelProfileReport.Row> order, List<AvelProfileReport.Row> sorted) {
        List<int[]> subtrees = new ArrayList<>();
        int start = from;
        while (start < to) {
            int end = start + 1;
            while (end < to && tree.get(end).depth() > tree.get(start).depth()) {
                end++;
            }
            subtrees.add(new int[] {start, end});
            start = end;
        }
        subtrees.sort(Comparator.comparing((int[] subtree) -> tree.get(subtree[0]), order));
        for (int[] subtree : subtrees) {
            sorted.add(tree.get(subtree[0]));
            appendSortedSiblings(tree, subtree[0] + 1, subtree[1], order, sorted);
        }
    }

    private static double sortKey(AvelProfileReport.Row row, int column) {
        return switch (column) {
            case 1 -> row.hasGpuTime() ? row.gpuMillis() : UNMEASURED_SORT_KEY;
            case 2 -> row.cpuMillis();
            default -> row.draws();
        };
    }

    private static List<AvelProfileReport.Row> compacted(List<AvelProfileReport.Row> tree) {
        List<AvelProfileReport.Row> shown = new ArrayList<>(MAX_ROWS);
        int[] childCounts = new int[tree.size() + 2];
        int skipDeeperThan = NO_SKIP;
        for (AvelProfileReport.Row row : tree) {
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

    private static String[][] tableLines(List<AvelProfileReport.Row> rows, AvelProfileReport report, Font font, int sortColumn) {
        Language language = Language.getInstance();
        String[][] lines = new String[rows.size() + LINES_ABOVE_ROW_LINES][];
        lines[0] = HEADER.clone();
        lines[0][0] = format(FPS_FORMAT, report.framesPerSecond());
        if (sortColumn != TREE_ORDER) {
            lines[0][sortColumn] += SORTED_MARK;
        }
        lines[1] = cells(translatedName(language, report.frame().label()), report.frame());
        for (int row = 0; row < rows.size(); row++) {
            AvelProfileReport.Row shownRow = rows.get(row);
            String name = translatedName(language, shownRow.label());
            lines[row + LINES_ABOVE_ROW_LINES] = cells(truncated(font, name, shownRow.depth() * INDENT_WIDTH), shownRow);
        }
        return lines;
    }

    private static String[] cells(String name, AvelProfileReport.Row row) {
        return new String[] {name, gpuText(row), format(MILLIS_FORMAT, row.cpuMillis()), format(COUNT_FORMAT, row.draws())};
    }

    private static int[] nameIndents(List<AvelProfileReport.Row> rows) {
        int[] indents = new int[rows.size() + LINES_ABOVE_ROW_LINES];
        for (int row = 0; row < rows.size(); row++) {
            indents[row + LINES_ABOVE_ROW_LINES] = rows.get(row).depth() * INDENT_WIDTH;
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

    private static int rowColor(List<AvelProfileReport.Row> rows, int row) {
        boolean hasChildren = row + 1 < rows.size() && rows.get(row + 1).depth() > rows.get(row).depth();
        return hasChildren ? GROUP_COLOR : TEXT_COLOR;
    }

    private static List<FormattedCharSequence> tooltipLines(AvelProfileReport.Row row, Font font) {
        Language language = Language.getInstance();
        AvelProfileLabel label = row.label();
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.addAll(font.split(Component.literal(translatedName(language, label)).withStyle(ChatFormatting.YELLOW), TOOLTIP_WIDTH));
        lines.add(Component.literal(label.scopeId()).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        String times = String.format(Locale.ROOT, TIMES_FORMAT, row.formattedGpuMillis(), row.cpuMillis());
        lines.add(Component.literal(times).getVisualOrderText());
        String counts = String.format(Locale.ROOT, COUNTS_FORMAT, row.runs(), row.draws(), row.stateChanges());
        lines.add(Component.literal(counts).getVisualOrderText());
        String help = language.getOrDefault(label.helpTranslationKey(), label.englishHelp());
        if (!help.isEmpty()) {
            lines.addAll(font.split(Component.literal(help).withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        }
        return List.copyOf(lines);
    }

    private static String translatedName(Language language, AvelProfileLabel label) {
        return label.readable(language.getOrDefault(label.translationKey(), label.englishTemplate()));
    }

    private static String truncated(Font font, String name, int indent) {
        int maxWidth = MAX_NAME_WIDTH - indent;
        if (font.width(name) <= maxWidth) {
            return name;
        }
        return font.plainSubstrByWidth(name, maxWidth - font.width(ELLIPSIS)).stripTrailing() + ELLIPSIS;
    }

    private static String gpuText(AvelProfileReport.Row row) {
        return row.hasGpuTime() ? format(MILLIS_FORMAT, row.gpuMillis()) : NOT_MEASURED;
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }
}
