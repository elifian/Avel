package dev.elifian.avel.common.gui.profiler;

import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.ACCENT;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.HEADER_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.HEADER_HEIGHT;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.HEADER_TEXT_Y;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.MUTED_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.PADDING;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.PANEL_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.ROW_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.SEPARATOR_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.TEXT_COLOR;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.colored;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.fill;
import static dev.elifian.avel.common.gui.profiler.AvelProfilerPainter.text;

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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** The detailed panel. Its width depends only on the language, so it does not move when the numbers change. */
final class AvelProfilerTable {
    static final int NO_ROW = -1;
    static final int TREE_ORDER = 0;
    static final int NO_COLUMN = -1;
    private static final int GPU_COLUMN = 1;
    private static final int CPU_COLUMN = 2;
    private static final int COLUMNS = 4;
    private static final int LINES_ABOVE_ROWS = 2;
    private static final int FIRST_ROW_TEXT = LINES_ABOVE_ROWS * COLUMNS;
    private static final int TOTAL_TEXT_Y = HEADER_HEIGHT + 2;
    private static final int ROWS_TOP = HEADER_HEIGHT + 12;
    private static final int ROW_HEIGHT = 11;
    private static final int ROW_TEXT_Y = 2;
    private static final int MAX_ROWS = 10;
    private static final int COMPACT_CHILD_ROWS = 3;
    private static final int NAME_WIDTH = 142;
    private static final int INDENT_WIDTH = 8;
    private static final int COLUMN_GAP = 6;
    private static final int TOOLTIP_WIDTH = 240;
    private static final int NO_SKIP = Integer.MAX_VALUE;
    private static final int NESTED_COLOR = 0xFFC8C8C8;
    private static final int NEGLIGIBLE_COLOR = 0xFF707070;
    private static final int HOVER_COLOR = 0x40FFFFFF;
    private static final int BAR_COLOR = 0x59FFC02E;
    private static final int BAR_EDGE_COLOR = 0xB0FFC02E;
    /** A cell below this share of the frame is dimmed; a row with only such cells stays out of the compact table. */
    private static final double NEGLIGIBLE_SHARE = 0.01;
    private static final double SMALLEST_SHOWN_DRAWS = 0.5;
    private static final String FPS_FORMAT = "%.0f FPS";
    private static final String KEY = "avel.profiler.";
    private static final String[] COLUMN_KEYS = {null, KEY + "column.gpu", KEY + "column.cpu", KEY + "column.draws"};
    private static final String[] WIDEST_CELLS = {null, "000.00", "000.00", "00000"};
    private static final String TOOLTIP_CPU_FORMAT = "%.3f";
    private static final String TOOLTIP_COUNT_FORMAT = "%.1f";
    private static final String MILLIS_FORMAT = "%.2f";
    private static final String COUNT_FORMAT = "%.0f";
    private static final String NOT_MEASURED = "-";
    private static final String ELLIPSIS = "\u2026";
    private static final double UNMEASURED_SORT_KEY = -1.0;

    private final List<AvelProfileReport.Row> rows;
    private final FormattedCharSequence[] texts;
    private final int[] textXs;
    private final int[] textColors;
    private final int[] barWidths;
    private final int[] columnEnds;
    private final int sortColumn;
    private final int sortedHeaderWidth;
    private final List<List<FormattedCharSequence>> tooltips;

    private AvelProfilerTable(List<AvelProfileReport.Row> rows, AvelProfileReport report, Font font, int sortColumn) {
        int textCount = (LINES_ABOVE_ROWS + rows.size()) * COLUMNS;
        this.rows = rows;
        this.texts = new FormattedCharSequence[textCount];
        this.textXs = new int[textCount];
        this.textColors = new int[textCount];
        this.barWidths = new int[rows.size()];
        this.sortColumn = sortColumn;
        this.tooltips = new ArrayList<>(Collections.nCopies(rows.size(), null));

        Language language = Language.getInstance();
        String[] headers = new String[COLUMNS];
        headers[0] = format(FPS_FORMAT, report.framesPerSecond());
        for (int column = 1; column < COLUMNS; column++) headers[column] = language.getOrDefault(COLUMN_KEYS[column]);
        this.columnEnds = columnEnds(headers, font);
        this.sortedHeaderWidth = font.width(headers[sortColumn]);
        placeHeader(headers, font);
        placeTotal(shortName(language, report.frame().label()), report.frame(), font);
        for (int row = 0; row < rows.size(); row++) placeRow(row, report.frame(), language, font);
    }

    static AvelProfilerTable layOut(AvelProfileReport report, Font font, boolean isFullTree, int sortColumn) {
        List<AvelProfileReport.Row> tree = sorted(report.rows(), sortColumn);
        List<AvelProfileReport.Row> rows = isFullTree ? tree : compacted(tree, report.frame());
        return new AvelProfilerTable(rows, report, font, sortColumn);
    }

    AvelProfilerTable refreshed(AvelProfileReport report, Font font) {
        HashMap<String, AvelProfileReport.Row> latest = new HashMap<>(2 * report.rows().size());
        for (AvelProfileReport.Row row : report.rows()) latest.put(row.label().scopeId(), row);
        List<AvelProfileReport.Row> rows = new ArrayList<>(this.rows.size());
        for (AvelProfileReport.Row shown : this.rows) {
            AvelProfileReport.Row row = latest.get(shown.label().scopeId());
            rows.add(row == null ? idle(shown) : row.atDepth(shown.depth()));
        }
        return new AvelProfilerTable(rows, report, font, this.sortColumn);
    }

    int width() {
        return this.columnEnds[COLUMNS - 1] + PADDING;
    }

    int height() {
        return ROWS_TOP + visibleRowCount() * ROW_HEIGHT;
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

    int rowsTop() {
        return ROWS_TOP;
    }

    int rowY(int row, int firstRow) {
        return ROWS_TOP + (row - firstRow) * ROW_HEIGHT;
    }

    int rowAt(int panelY, int firstRow) {
        if (panelY < ROWS_TOP) return NO_ROW;
        int visibleRow = (panelY - ROWS_TOP) / ROW_HEIGHT;
        return visibleRow < visibleRowCount() ? firstRow + visibleRow : NO_ROW;
    }

    int headerColumnAt(int panelX, int panelY) {
        if (panelY >= HEADER_HEIGHT) return NO_COLUMN;
        for (int column = 0; column < COLUMNS; column++) {
            if (panelX < this.columnEnds[column] + COLUMN_GAP / 2) return column;
        }
        return NO_COLUMN;
    }

    void draw(GuiGraphics graphics, Font font, int left, int top, int firstRow, int hoveredRow) {
        int right = left + width();
        fill(graphics, left, top, right, top + height(), PANEL_COLOR);
        fill(graphics, left, top, right, top + HEADER_HEIGHT, HEADER_COLOR);
        fill(graphics, left + PADDING, top + ROWS_TOP - 1, right - PADDING, top + ROWS_TOP, SEPARATOR_COLOR);
        if (this.sortColumn != TREE_ORDER) {
            int end = left + this.columnEnds[this.sortColumn];
            fill(graphics, end - this.sortedHeaderWidth, top + HEADER_HEIGHT - 1, end, top + HEADER_HEIGHT, ACCENT);
        }
        int endRow = firstRow + visibleRowCount();
        for (int row = firstRow; row < endRow; row++) drawRowFills(graphics, left, top + rowY(row, firstRow), right, row, row == hoveredRow);
        drawLine(graphics, font, left, top + HEADER_TEXT_Y, 0);
        drawLine(graphics, font, left, top + TOTAL_TEXT_Y, COLUMNS);
        for (int row = firstRow; row < endRow; row++) drawLine(graphics, font, left, top + rowY(row, firstRow) + ROW_TEXT_Y, FIRST_ROW_TEXT + row * COLUMNS);
    }

    private void drawRowFills(GuiGraphics graphics, int left, int rowTop, int right, int row, boolean isHovered) {
        int rowBottom = rowTop + ROW_HEIGHT;
        if (row % 2 == 0) fill(graphics, left, rowTop, right, rowBottom, ROW_COLOR);
        int barWidth = this.barWidths[row];
        if (barWidth > 0) {
            fill(graphics, left, rowTop, left + barWidth, rowBottom - 1, BAR_COLOR);
            fill(graphics, left, rowBottom - 1, left + barWidth, rowBottom, BAR_EDGE_COLOR);
        }
        if (isHovered) fill(graphics, left, rowTop, right, rowBottom, HOVER_COLOR);
    }

    private void drawLine(GuiGraphics graphics, Font font, int left, int y, int firstText) {
        for (int text = firstText; text < firstText + COLUMNS; text++) text(graphics, font, this.texts[text], left + this.textXs[text], y, this.textColors[text]);
    }

    List<FormattedCharSequence> tooltip(int row, Font font) {
        List<FormattedCharSequence> lines = this.tooltips.get(row);
        if (lines == null) {
            lines = tooltipLines(this.rows.get(row), font);
            this.tooltips.set(row, lines);
        }
        return lines;
    }

    private void placeHeader(String[] headers, Font font) {
        place(0, headers[0], PADDING, ACCENT);
        for (int column = 1; column < COLUMNS; column++) placeCell(column, headers[column], column, font, column == this.sortColumn ? ACCENT : MUTED_COLOR);
    }

    private void placeTotal(String name, AvelProfileReport.Row frame, Font font) {
        place(COLUMNS, truncated(font, name, NAME_WIDTH), PADDING, TEXT_COLOR);
        for (int column = 1; column < COLUMNS; column++) placeCell(COLUMNS + column, cell(frame, column), column, font, ACCENT);
    }

    private void placeRow(int index, AvelProfileReport.Row frame, Language language, Font font) {
        AvelProfileReport.Row row = this.rows.get(index);
        int firstText = FIRST_ROW_TEXT + index * COLUMNS;
        int indent = row.depth() * INDENT_WIDTH;
        place(firstText, truncated(font, shortName(language, row.label()), NAME_WIDTH - indent), PADDING + indent, row.depth() == 0 ? TEXT_COLOR : NESTED_COLOR);
        for (int column = 1; column < COLUMNS; column++) {
            placeCell(firstText + column, cell(row, column), column, font, isNegligible(row, frame, column) ? NEGLIGIBLE_COLOR : TEXT_COLOR);
        }
        this.barWidths[index] = barWidth(row, frame);
    }

    /** The share of the frame in the sorted column; in tree order, of GPU time, or of CPU time without a GPU timer. */
    private int barWidth(AvelProfileReport.Row row, AvelProfileReport.Row frame) {
        int column = this.sortColumn != TREE_ORDER ? this.sortColumn : frame.hasGpuTime() ? GPU_COLUMN : CPU_COLUMN;
        double total = value(frame, column);
        double part = value(row, column);
        return total > 0.0 && part > 0.0 ? (int) Math.round(this.columnEnds[0] * Mth.clamp(part / total, 0.0, 1.0)) : 0;
    }

    private void placeCell(int text, String content, int column, Font font, int color) {
        place(text, content, this.columnEnds[column] - font.width(content), color);
    }

    private void place(int text, String content, int x, int color) {
        this.texts[text] = Component.literal(content).getVisualOrderText();
        this.textXs[text] = x;
        this.textColors[text] = color;
    }

    private static int[] columnEnds(String[] headers, Font font) {
        int[] ends = new int[COLUMNS];
        ends[0] = PADDING + NAME_WIDTH;
        for (int column = 1; column < COLUMNS; column++) ends[column] = ends[column - 1] + COLUMN_GAP + Math.max(font.width(headers[column]), font.width(WIDEST_CELLS[column]));
        return ends;
    }

    private static boolean isNegligible(AvelProfileReport.Row row, AvelProfileReport.Row frame, int column) {
        double value = value(row, column);
        if (Double.isNaN(value)) return true;
        return value < (column == GPU_COLUMN || column == CPU_COLUMN ? NEGLIGIBLE_SHARE * value(frame, column) : SMALLEST_SHOWN_DRAWS);
    }

    private static boolean isNegligible(AvelProfileReport.Row row, AvelProfileReport.Row frame) {
        for (int column = 1; column < COLUMNS; column++) {
            if (!isNegligible(row, frame, column)) return false;
        }
        return true;
    }

    private static double value(AvelProfileReport.Row row, int column) {
        return switch (column) {
            case GPU_COLUMN -> row.gpuMillis();
            case CPU_COLUMN -> row.cpuMillis();
            default -> row.draws();
        };
    }

    private static String cell(AvelProfileReport.Row row, int column) {
        double value = value(row, column);
        if (Double.isNaN(value)) return NOT_MEASURED;
        return format(column == GPU_COLUMN || column == CPU_COLUMN ? MILLIS_FORMAT : COUNT_FORMAT, value);
    }

    private static AvelProfileReport.Row idle(AvelProfileReport.Row row) {
        return new AvelProfileReport.Row(row.label(), row.hasGpuTime() ? 0.0 : Double.NaN, 0.0, 0.0, 0.0, 0.0, row.scope(), row.depth());
    }

    private static List<AvelProfileReport.Row> sorted(List<AvelProfileReport.Row> tree, int sortColumn) {
        if (sortColumn == TREE_ORDER) return tree;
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
            while (end < to && tree.get(end).depth() > tree.get(start).depth()) end++;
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
        double value = value(row, column);
        return Double.isNaN(value) ? UNMEASURED_SORT_KEY : value;
    }

    private static List<AvelProfileReport.Row> compacted(List<AvelProfileReport.Row> tree, AvelProfileReport.Row frame) {
        List<AvelProfileReport.Row> shown = new ArrayList<>(MAX_ROWS);
        int[] childCounts = new int[tree.size() + 2];
        int skipDeeperThan = NO_SKIP;
        for (AvelProfileReport.Row row : tree) {
            int depth = row.depth();
            if (depth > skipDeeperThan) continue;
            skipDeeperThan = NO_SKIP;
            if (isNegligible(row, frame) || depth > 0 && childCounts[depth]++ >= COMPACT_CHILD_ROWS) {
                skipDeeperThan = depth;
                continue;
            }
            shown.add(row);
            childCounts[depth + 1] = 0;
            if (shown.size() == MAX_ROWS) break;
        }
        return shown;
    }

    private static List<FormattedCharSequence> tooltipLines(AvelProfileReport.Row row, Font font) {
        Language language = Language.getInstance();
        AvelProfileLabel label = row.label();
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.addAll(font.split(colored(Component.literal(translatedName(language, label)), ACCENT), TOOLTIP_WIDTH));
        lines.add(Component.literal(label.scopeId()).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        lines.addAll(font.split(Component.translatable(KEY + "tooltip.times", row.formattedGpuMillis(), format(TOOLTIP_CPU_FORMAT, row.cpuMillis())), TOOLTIP_WIDTH));
        lines.addAll(font.split(Component.translatable(KEY + "tooltip.counts", format(TOOLTIP_COUNT_FORMAT, row.runs()), format(TOOLTIP_COUNT_FORMAT, row.draws()), format(TOOLTIP_COUNT_FORMAT, row.stateChanges())), TOOLTIP_WIDTH));
        String help = language.getOrDefault(label.helpTranslationKey(), label.englishHelp());
        if (!help.isEmpty()) {
            lines.addAll(font.split(Component.literal(help).withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        }
        return List.copyOf(lines);
    }

    private static String translatedName(Language language, AvelProfileLabel label) {
        return label.readable(language.getOrDefault(label.translationKey(), label.englishTemplate()));
    }

    /** The argument alone when there is one: a prefix such as "External render:" would push the name itself out of the column. The tooltip has both. */
    private static String shortName(Language language, AvelProfileLabel label) {
        return label.argument() == null ? translatedName(language, label) : label.argument();
    }

    private static String truncated(Font font, String name, int maxWidth) {
        if (font.width(name) <= maxWidth) return name;
        return font.plainSubstrByWidth(name, maxWidth - font.width(ELLIPSIS)).stripTrailing() + ELLIPSIS;
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }
}
