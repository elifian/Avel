package dev.elifian.chaoslumen.common.gui.screen;

import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ACCENT;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ERROR;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.MUTED;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuScreen;
import dev.elifian.chaoslumen.common.gui.widget.LumenFlatButton;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public class LumenPackScreen extends LumenStyledScreen {
    private static final int LIST_TOP = MARGIN + ROW_HEIGHT + GROUP_GAP;
    private static final int MAX_PROBLEM_LINES = 4;
    private static final int PROBLEM_LINE_HEIGHT = 11;
    private static final int BUTTON_TEXT_PADDING = 12;
    private static final int NO_PACKS_NOTE_GAP = 6;
    private static final int OFF_ROW_ONLY = 1;

    private final Runnable onReturnToParent;
    private final Component heading;
    private final List<PackRow> rows = new ArrayList<>();
    private LumenPack seenPack;
    private List<String> seenProblems = List.of();
    private int listWidth;
    private int packListBottom;
    private double scroll;

    public LumenPackScreen(Screen parent) {
        this(parent, () -> {
        });
    }

    public LumenPackScreen(Screen parent, Runnable onReturnToParent) {
        super(Component.translatable("chaoslumen.packs.title"), parent);
        this.onReturnToParent = onReturnToParent;
        this.heading = titleHeaderText(this.title);
    }

    public static Component currentPackLabel() {
        String selected = LumenRuntimeManager.get().selectedPackName();
        return PackRow.labelOf(selected);
    }

    @Override
    protected void init() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        this.seenPack = manager.loadedPack();
        this.seenProblems = manager.lastProblems();
        this.listPackRows(manager);
        int problemLines = this.visibleProblemLineCount();
        int problemsHeight = problemLines == 0 ? 0 : (problemLines + 1) * PROBLEM_LINE_HEIGHT + MARGIN;
        this.packListBottom = this.listBottom() - problemsHeight;
        this.listWidth = this.width - 2 * MARGIN - SCROLLBAR_SPACE;
        this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
        this.addBottomButtonsFromRight();
    }

    private void listPackRows(LumenRuntimeManager manager) {
        this.rows.clear();
        this.rows.add(PackRow.OFF);
        manager.availablePacks().forEach(pack -> this.rows.add(new PackRow(pack)));
        String configured = manager.configuredPackName();
        boolean isConfiguredPackMissing = configured != null && !this.rows.contains(new PackRow(configured));
        if (isConfiguredPackMissing) {
            this.rows.add(new PackRow(configured));
        }
    }

    private void addBottomButtonsFromRight() {
        LumenFlatButton done = this.addButton(this.width - MARGIN, CommonComponents.GUI_DONE, this::onClose);
        LumenFlatButton options = this.addButton(done.getX() - MARGIN,
                Component.translatable("chaoslumen.packs.options"),
                () -> this.minecraft.setScreen(new LumenOptionsScreen(this)));
        options.active = this.seenPack != null;
        LumenFlatButton openFolder = this.addButton(options.getX() - MARGIN,
                Component.translatable("chaoslumen.packs.open_folder"), this::openPackFolder);
        LumenFlatButton preview = this.addButton(openFolder.getX() - MARGIN,
                Component.translatable("chaoslumen.screen.preview"), this::startPreview);
        preview.active = this.canPreview();
    }

    private LumenFlatButton addButton(int right, Component message, Runnable action) {
        int width = Math.max(BUTTON_WIDTH, this.font.width(message) + BUTTON_TEXT_PADDING);
        return this.addRenderableWidget(new LumenFlatButton(right - width, this.buttonTop(), width, BUTTON_HEIGHT,
                message, action));
    }

    @Override
    public void tick() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        boolean hasLoadStateChanged = manager.loadedPack() != this.seenPack
                || !manager.lastProblems().equals(this.seenProblems);
        if (hasLoadStateChanged) {
            this.rebuildWidgets();
        }
    }

    @Override
    LumenMenuScreen menuScreen() {
        return LumenMenuScreen.PACKS;
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderTitleHeader(graphics, MARGIN, MARGIN, this.listWidth, this.heading,
                Component.translatable("chaoslumen.packs.subtitle"));
        this.renderPackRows(graphics, mouseX, mouseY);
        renderScrollbar(graphics, MARGIN + this.listWidth + MARGIN, LIST_TOP, this.packListBottom, this.scroll,
                this.contentHeight());
        if (this.rows.size() == OFF_ROW_ONLY) {
            graphics.drawCenteredString(this.font, Component.translatable("chaoslumen.packs.none"),
                    MARGIN + this.listWidth / 2, LIST_TOP + ROW_HEIGHT + NO_PACKS_NOTE_GAP, color(MUTED));
        }
        this.renderProblems(graphics);
    }

    private void renderPackRows(GuiGraphics graphics, int mouseX, int mouseY) {
        String selected = LumenRuntimeManager.get().selectedPackName();
        graphics.enableScissor(MARGIN, LIST_TOP, MARGIN + this.listWidth, this.packListBottom);
        for (int i = 0; i < this.rows.size(); i++) {
            int y = LIST_TOP + i * ROW_HEIGHT - (int) this.scroll;
            boolean isVisible = y + ROW_HEIGHT > LIST_TOP && y < this.packListBottom;
            if (isVisible) {
                this.renderPackRow(graphics, this.rows.get(i), y, selected, mouseX, mouseY);
            }
        }
        graphics.disableScissor();
    }

    private void renderPackRow(GuiGraphics graphics, PackRow row, int y, String selected, int mouseX, int mouseY) {
        int rowX = MARGIN + ROW_INSET;
        int rowWidth = this.listWidth - ROW_INSET;
        boolean isSelected = Objects.equals(row.packName(), selected);
        boolean isHovered = mouseX >= rowX && mouseX < rowX + rowWidth
                && mouseY >= Math.max(y, LIST_TOP) && mouseY < Math.min(y + ROW_HEIGHT, this.packListBottom);
        renderRowBackground(graphics, rowX, y, rowWidth, ROW_HEIGHT, isHovered);
        if (isSelected) {
            renderRowMarker(graphics, rowX, y, ROW_HEIGHT);
        }
        Component status = isSelected ? this.loadStatus(row) : null;
        int statusWidth = status == null ? 0
                : this.renderValue(graphics, rowX + rowWidth, y, status, rowWidth / 2, color(MUTED));
        this.renderLabel(graphics, rowX, y, rowWidth, row.label(), isSelected ? color(ACCENT) : color(TEXT),
                statusWidth);
    }

    private Component loadStatus(PackRow row) {
        if (row.isOff()) {
            return null;
        }
        if (this.seenPack != null && row.packName().equals(this.seenPack.name())) {
            return Component.translatable("chaoslumen.packs.active");
        }
        if (this.seenProblems.isEmpty()) {
            return Component.translatable("chaoslumen.packs.loading");
        }
        return Component.translatable("chaoslumen.packs.failed").withStyle(style -> style.withColor(color(ERROR)));
    }

    private void renderProblems(GuiGraphics graphics) {
        int lineCount = this.visibleProblemLineCount();
        if (lineCount == 0) {
            return;
        }
        int top = this.packListBottom + MARGIN;
        graphics.drawString(this.font, Component.translatable("chaoslumen.packs.problems"), MARGIN, top, color(ERROR));
        for (int i = 0; i < lineCount; i++) {
            Component problem = Component.literal(this.seenProblems.get(i));
            int lineY = top + (i + 1) * PROBLEM_LINE_HEIGHT;
            graphics.drawString(this.font, this.fitToWidth(problem, this.listWidth), MARGIN, lineY, color(ERROR));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !this.isOverPackList(mouseX, mouseY)) {
            return false;
        }
        int index = (int) ((mouseY - LIST_TOP + this.scroll) / ROW_HEIGHT);
        if (index < 0 || index >= this.rows.size()) {
            return false;
        }
        this.playClickSound();
        this.select(this.rows.get(index));
        return true;
    }

    private boolean isOverPackList(double mouseX, double mouseY) {
        return mouseY >= LIST_TOP && mouseY < this.packListBottom && mouseX >= MARGIN + ROW_INSET
                && mouseX < MARGIN + this.listWidth;
    }

    private void select(PackRow row) {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        if (!Objects.equals(row.packName(), manager.selectedPackName())) {
            manager.selectPack(row.packName());
        }
    }

//#if MC >= 1.21.1
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        this.scroll = Mth.clamp(this.scroll - scrollY * SCROLL_STEP, 0.0, this.maxScroll());
        return true;
    }
//#else
    //$$ @Override
    //$$ public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        //$$ this.scroll = Mth.clamp(this.scroll - delta * SCROLL_STEP, 0.0, this.maxScroll());
        //$$ return true;
    //$$ }
//#endif

    @Override
    public void onClose() {
        super.onClose();
        this.onReturnToParent.run();
    }

    private int visibleProblemLineCount() {
        return Math.min(MAX_PROBLEM_LINES, this.seenProblems.size());
    }

    private int contentHeight() {
        return this.rows.size() * ROW_HEIGHT;
    }

    private double maxScroll() {
        return Math.max(0, this.contentHeight() - (this.packListBottom - LIST_TOP));
    }

    private void openPackFolder() {
        Path directory = LumenRuntimeManager.get().shaderpacksDirectory();
        try {
            Files.createDirectories(directory);
        } catch (IOException exception) {
            ChaosLumen.LOGGER.warn("Could not create shader pack folder {}", directory, exception);
            return;
        }
        Util.getPlatform().openFile(directory.toFile());
    }

    private record PackRow(String packName) {
        static final PackRow OFF = new PackRow(null);

        static Component labelOf(String packName) {
            return packName == null ? Component.translatable("chaoslumen.packs.off") : Component.literal(packName);
        }

        boolean isOff() {
            return this.packName == null;
        }

        Component label() {
            return labelOf(this.packName);
        }
    }
}
