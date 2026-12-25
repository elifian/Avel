package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.PALETTE;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.color;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.SCROLLBAR_WIDTH;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.SCROLL_STEP;

import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.chaoslib.core.screen.ChaosStyledScreen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

final class AvelTextPanel {
    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 10;
    private static final int BORDER = 1;
    private static final int SCROLLBAR_GAP = 1;
    private static final int TAB_WIDTH = 4;
    private static final int MAX_EDGE_SCROLL = 2 * LINE_HEIGHT;
    private static final int SELECTION_ALPHA = 0x80000000;
    private static final int RGB = 0x00FFFFFF;

    private enum Drag {
        NONE, SELECTION, VERTICAL, HORIZONTAL
    }

    private record Caret(int line, int column) implements Comparable<Caret> {
        @Override
        public int compareTo(Caret other) {
            return this.line != other.line ? Integer.compare(this.line, other.line) : Integer.compare(this.column, other.column);
        }
    }

    private final Font font;
    private final AvelMenuColor textColor;
    private List<String> source = List.of();
    private final List<String> lines = new ArrayList<>();
    private int contentWidth;
    private int left;
    private int top;
    private int right;
    private int bottom;
    private double scrollX;
    private double scrollY;
    private Caret anchor;
    private Caret caret;
    private Drag drag = Drag.NONE;
    private boolean isFocused;

    AvelTextPanel(Font font, AvelMenuColor textColor) {
        this.font = font;
        this.textColor = textColor;
    }

    static int heightFor(int lineCount) {
        return 2 * BORDER + PADDING + lineCount * LINE_HEIGHT + SCROLLBAR_GAP + SCROLLBAR_WIDTH;
    }

    void setText(List<String> paragraphs) {
        if (paragraphs.equals(this.source)) return;
        this.source = paragraphs;
        this.lines.clear();
        for (String paragraph : paragraphs) {
            for (String line : paragraph.split("\r?\n", -1)) this.lines.add(line.replace("\t", " ".repeat(TAB_WIDTH)));
        }
        this.contentWidth = 0;
        for (String line : this.lines) this.contentWidth = Math.max(this.contentWidth, this.font.width(line));
        this.anchor = null;
        this.caret = null;
        this.scrollX = 0.0;
        this.scrollY = 0.0;
    }

    void setBounds(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        this.clampScroll();
    }

    int lineCount() {
        return this.lines.size();
    }

    String text() {
        return String.join("\n", this.lines);
    }

    String selectedText() {
        if (!this.hasSelection()) return "";
        Caret start = this.selectionStart();
        Caret end = this.selectionEnd();
        if (start.line == end.line) return this.lines.get(start.line).substring(start.column, end.column);
        StringBuilder text = new StringBuilder(this.lines.get(start.line).substring(start.column));
        for (int line = start.line + 1; line < end.line; line++) text.append('\n').append(this.lines.get(line));
        return text.append('\n').append(this.lines.get(end.line), 0, end.column).toString();
    }

    boolean hasSelection() {
        return this.anchor != null && !this.anchor.equals(this.caret);
    }

    void selectAll() {
        if (this.lines.isEmpty()) return;
        int last = this.lines.size() - 1;
        this.anchor = new Caret(0, 0);
        this.caret = new Caret(last, this.lines.get(last).length());
    }

    boolean isFocused() {
        return this.isFocused;
    }

    boolean isDragging() {
        return this.drag != Drag.NONE;
    }

    boolean isOver(double mouseX, double mouseY) {
        return mouseX >= this.left && mouseX < this.right && mouseY >= this.top && mouseY < this.bottom;
    }

    boolean mouseClicked(double mouseX, double mouseY, boolean extendsSelection) {
        this.isFocused = this.isOver(mouseX, mouseY);
        if (!this.isFocused) return false;
        if (ChaosStyledScreen.isOverScrollbar(mouseX, mouseY, this.verticalBarX(), this.textTop(), this.textBottom())) {
            this.drag = Drag.VERTICAL;
        } else if (mouseY >= this.horizontalBarY() - SCROLLBAR_GAP && mouseX < this.textRight()) {
            this.drag = Drag.HORIZONTAL;
        } else if (!this.lines.isEmpty()) {
            Caret clicked = this.caretAt(mouseX, mouseY);
            if (!extendsSelection || this.anchor == null) this.anchor = clicked;
            this.caret = clicked;
            this.drag = Drag.SELECTION;
        }
        this.followDrag(mouseX, mouseY);
        return true;
    }

    void mouseReleased() {
        this.drag = Drag.NONE;
    }

    void mouseScrolled(double scrollX, double scrollY, boolean isSideways) {
        this.scrollX -= (isSideways ? scrollY : scrollX) * SCROLL_STEP;
        if (!isSideways) this.scrollY -= scrollY * SCROLL_STEP;
        this.clampScroll();
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY) {
        this.followDrag(mouseX, mouseY);
        ChaosStyledScreen.renderControl(graphics, this.left, this.top, this.right, this.bottom, this.isFocused, false);
        int textLeft = this.textLeft();
        int textTop = this.textTop();
        graphics.enableScissor(textLeft, textTop, this.textRight(), this.textBottom());
        int first = Math.max(0, (int) (this.scrollY / LINE_HEIGHT));
        int last = Math.min(this.lines.size() - 1, (int) ((this.scrollY + this.textBottom() - textTop) / LINE_HEIGHT));
        int x = textLeft - (int) this.scrollX;
        for (int line = first; line <= last; line++) {
            int y = textTop + line * LINE_HEIGHT - (int) this.scrollY;
            this.renderSelection(graphics, line, x, y);
            graphics.drawString(this.font, this.lines.get(line), x, y + 1, color(this.textColor));
        }
        graphics.disableScissor();
        ChaosStyledScreen.renderScrollbar(graphics, PALETTE, this.verticalBarX(), textTop, this.textBottom(), this.scrollY, this.contentHeight());
        ChaosStyledScreen.renderHorizontalScrollbar(graphics, PALETTE, this.horizontalBarY(), textLeft, this.textRight(), this.scrollX, this.contentWidth);
    }

    private void renderSelection(GuiGraphics graphics, int line, int x, int y) {
        if (!this.hasSelection()) return;
        Caret start = this.selectionStart();
        Caret end = this.selectionEnd();
        if (line < start.line || line > end.line) return;
        String text = this.lines.get(line);
        int from = line == start.line ? start.column : 0;
        int to = line == end.line ? end.column : text.length();
        int fromX = x + this.font.width(text.substring(0, from));
        int toX = x + this.font.width(text.substring(0, to)) + (line < end.line ? this.font.width(" ") : 0);
        graphics.fill(fromX, y, toX, y + LINE_HEIGHT, (color(ACCENT) & RGB) | SELECTION_ALPHA);
    }

    private void followDrag(double mouseX, double mouseY) {
        switch (this.drag) {
            case VERTICAL -> this.scrollY = ChaosStyledScreen.scrollAt(mouseY, this.textTop(), this.textBottom(), this.contentHeight());
            case HORIZONTAL -> this.scrollX = ChaosStyledScreen.scrollAt(mouseX, this.textLeft(), this.textRight(), this.contentWidth);
            case SELECTION -> {
                this.scrollX += edgeScroll(mouseX, this.textLeft(), this.textRight());
                this.scrollY += edgeScroll(mouseY, this.textTop(), this.textBottom());
                this.clampScroll();
                this.caret = this.caretAt(mouseX, mouseY);
            }
            case NONE -> {
            }
        }
    }

    private static double edgeScroll(double mouse, int start, int end) {
        if (mouse < start) return -Math.min(MAX_EDGE_SCROLL, start - mouse);
        if (mouse >= end) return Math.min(MAX_EDGE_SCROLL, mouse - end + 1);
        return 0.0;
    }

    private Caret caretAt(double mouseX, double mouseY) {
        int line = Mth.clamp((int) Math.floor((mouseY - this.textTop() + this.scrollY) / LINE_HEIGHT), 0, this.lines.size() - 1);
        String text = this.lines.get(line);
        int offset = (int) (mouseX - this.textLeft() + this.scrollX);
        if (offset <= 0) return new Caret(line, 0);
        int column = this.font.plainSubstrByWidth(text, offset).length();
        if (column < text.length()) {
            int before = this.font.width(text.substring(0, column));
            int after = this.font.width(text.substring(0, column + 1));
            if (offset - before > (after - before) / 2) column++;
        }
        return new Caret(line, column);
    }

    private Caret selectionStart() {
        return this.anchor.compareTo(this.caret) <= 0 ? this.anchor : this.caret;
    }

    private Caret selectionEnd() {
        return this.anchor.compareTo(this.caret) <= 0 ? this.caret : this.anchor;
    }

    private void clampScroll() {
        this.scrollX = Mth.clamp(this.scrollX, 0.0, Math.max(0, this.contentWidth - (this.textRight() - this.textLeft())));
        this.scrollY = Mth.clamp(this.scrollY, 0.0, Math.max(0, this.contentHeight() - (this.textBottom() - this.textTop())));
    }

    private int contentHeight() {
        return this.lines.size() * LINE_HEIGHT;
    }

    private int textLeft() {
        return this.left + BORDER + PADDING;
    }

    private int textTop() {
        return this.top + BORDER + PADDING;
    }

    private int textRight() {
        return this.verticalBarX() - SCROLLBAR_GAP;
    }

    private int textBottom() {
        return this.horizontalBarY() - SCROLLBAR_GAP;
    }

    private int verticalBarX() {
        return this.right - BORDER - SCROLLBAR_WIDTH;
    }

    private int horizontalBarY() {
        return this.bottom - BORDER - SCROLLBAR_WIDTH;
    }
}
