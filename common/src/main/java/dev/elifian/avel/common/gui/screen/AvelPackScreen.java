package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ERROR;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.convert.AvelPackConverter;
import dev.elifian.avel.common.runtime.AvelGraphRuntime;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.core.screen.ChaosFlatButton;
import dev.elifian.chaoslib.core.screen.ChaosRowKeys;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC < 26.3
import net.minecraft.Util;
//#endif
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.Blaze3D;
//$$ import net.minecraft.client.input.KeyEvent;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

public class AvelPackScreen extends AvelStyledScreen {
    private static final int LIST_TOP = MARGIN + ROW_HEIGHT + GROUP_GAP;
    private static final int MAX_PROBLEM_LINES = 8;
    private static final int PROBLEM_LINE_HEIGHT = 11;
    private static final int BUTTON_TEXT_PADDING = 12;
    private static final int NO_PACKS_NOTE_GAP = 6;
    private static final int OFF_ROW_ONLY = 1;
    private static final int PROGRESS_BAR_HEIGHT = 2;

    private final Runnable onReturnToParent;
    private final List<PackRow> rows = new ArrayList<>();
    private AvelPack seenPack;
    private List<String> seenProblems = List.of();
    private int listWidth;
    private int packListBottom;
    private double scroll;
    private int focusedIndex = ChaosRowKeys.NO_FOCUS;
    private boolean isConverting;
    private volatile ConversionProgress conversionProgress;
    private Component conversionError;
    private List<String> conversionLeftOut = List.of();
    private List<String> panelLines = List.of();
    private AvelTextPanel problemsPanel;
    private ChaosFlatButton copyButton;
    private int problemsTop;
    private int convertLinkLeft;
    private int convertLinkRight;

    public AvelPackScreen(Screen parent) {
        this(parent, () -> {
        });
    }

    public AvelPackScreen(Screen parent, Runnable onReturnToParent) {
        super(Component.translatable("avel.packs.title"), parent);
        this.onReturnToParent = onReturnToParent;
    }

    public static Component currentPackLabel() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!manager.canRunPacks()) return Component.translatable("avel.packs.needs_vulkan");
        return PackRow.labelOf(manager.selectedPackName());
    }

    @Override
    protected void init() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        this.seenPack = manager.loadedPack();
        this.seenProblems = manager.lastProblems();
        this.listPackRows(manager);
        this.focusedIndex = ChaosRowKeys.NO_FOCUS;
        this.listWidth = this.width - 2 * MARGIN - SCROLLBAR_SPACE;
        this.packListBottom = this.layOutProblems();
        this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
        this.addBottomButtons();
    }

    private int layOutProblems() {
        if (this.problemsPanel == null) this.problemsPanel = new AvelTextPanel(this.font, ERROR);
        List<String> lines = new ArrayList<>(this.conversionLeftOut);
        lines.addAll(this.seenProblems);
        this.panelLines = lines;
        this.problemsPanel.setText(lines);
        if (lines.isEmpty()) {
            this.problemsPanel.setBounds(0, 0, 0, 0);
            return this.listBottom();
        }
        int lineCount = Math.min(MAX_PROBLEM_LINES, this.problemsPanel.lineCount());
        int boxHeight = Math.min(AvelTextPanel.heightFor(lineCount), (this.listBottom() - LIST_TOP) / 2);
        this.problemsPanel.setBounds(MARGIN, this.listBottom() - boxHeight, this.width - MARGIN, this.listBottom());
        this.problemsTop = this.listBottom() - boxHeight - GROUP_GAP - ROW_HEIGHT;
        Component copy = Component.translatable("avel.packs.copy");
        int copyWidth = Math.max(BUTTON_WIDTH, this.font.width(copy) + BUTTON_TEXT_PADDING);
        this.copyButton = this.addRenderableWidget(new ChaosFlatButton(this.width - MARGIN - copyWidth, this.problemsTop, copyWidth, ROW_HEIGHT, copy, this::copyProblems));
        return this.problemsTop - MARGIN;
    }

    private void copyProblems() {
        this.minecraft.keyboardHandler.setClipboard(this.problemsPanel.text());
        this.copyButton.setMessage(Component.translatable("avel.packs.copied"));
    }

    private void listPackRows(AvelRuntimeManager manager) {
        this.rows.clear();
        this.rows.add(PackRow.OFF);
        if (!manager.canRunPacks()) return;
        manager.availablePacks().forEach(pack -> this.rows.add(new PackRow(pack)));
        String configured = manager.configuredPackName();
        boolean isConfiguredPackMissing = configured != null && !this.rows.contains(new PackRow(configured));
        if (isConfiguredPackMissing) this.rows.add(new PackRow(configured));
    }

    private void addBottomButtons() {
        ChaosFlatButton preview = this.addButton(withPreviewKey(Component.translatable("avel.screen.preview")), this::startPreview);
        preview.active = this.canPreview();
        ChaosFlatButton openFolder = this.addButton(Component.translatable("avel.packs.open_folder"), this::openPackFolder);
        ChaosFlatButton options = this.addButton(Component.translatable("avel.packs.options"), () -> this.minecraft.setScreen(new AvelOptionsScreen(this)));
        options.active = this.seenPack != null;
        ChaosFlatButton pipeline = this.addButton(Component.translatable("avel.packs.pipeline"), () -> this.minecraft.setScreen(new AvelPipelineScreen(this)));
        pipeline.active = this.seenPack != null;
        ChaosFlatButton done = this.addButton(CommonComponents.GUI_DONE, this::onClose);
        this.alignFromRight(List.of(preview, openFolder, options, pipeline, done));
    }

    private ChaosFlatButton addButton(Component message, Runnable action) {
        int width = Math.max(BUTTON_WIDTH, this.font.width(message) + BUTTON_TEXT_PADDING);
        return this.addRenderableWidget(new ChaosFlatButton(0, this.buttonTop(), width, BUTTON_HEIGHT, message, action));
    }

    private void alignFromRight(List<ChaosFlatButton> buttons) {
        int available = this.width - (buttons.size() + 1) * MARGIN;
        int wanted = 0;
        for (ChaosFlatButton button : buttons) wanted += button.getWidth();
        int right = this.width - MARGIN;
        for (int i = buttons.size() - 1; i >= 0; i--) {
            ChaosFlatButton button = buttons.get(i);
            if (wanted > available) button.setWidth(button.getWidth() * available / wanted);
            button.setX(right - button.getWidth());
            right = button.getX() - MARGIN;
        }
    }

    @Override
    public void tick() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        boolean hasLoadStateChanged = manager.loadedPack() != this.seenPack || !manager.lastProblems().equals(this.seenProblems);
        if (hasLoadStateChanged) this.rebuildWidgets();
    }

    @Override
    AvelMenuScreen menuScreen() {
        return AvelMenuScreen.PACKS;
    }

    @Override
    protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        ConversionProgress progress = this.conversionProgress;
        Component subtitle = this.conversionError != null ? this.conversionError : progress != null ? progress.label() : Component.translatable("avel.packs.subtitle");
        this.renderTitleHeader(graphics, MARGIN, MARGIN, this.listWidth, this.title, subtitle);
        if (progress != null) {
            int barTop = MARGIN + ROW_HEIGHT - PROGRESS_BAR_HEIGHT;
            graphics.fill(MARGIN, barTop, MARGIN + (int) (this.listWidth * progress.fraction()), MARGIN + ROW_HEIGHT, color(ACCENT));
        }
        this.renderPackRows(graphics);
        renderScrollbar(graphics, PALETTE, MARGIN + this.listWidth + MARGIN, LIST_TOP, this.packListBottom, this.scroll, this.contentHeight());
        if (!AvelRuntimeManager.get().canRunPacks()) {
            this.renderListNote(graphics, Component.translatable("avel.packs.unsupported_backend"), color(ERROR));
        } else if (this.rows.size() == OFF_ROW_ONLY) {
            this.renderListNote(graphics, Component.translatable("avel.packs.none"), color(MUTED));
        }
        this.renderProblems(graphics, mouseX, mouseY);
    }

    private void renderListNote(GuiGraphics graphics, Component note, int color) {
        int y = LIST_TOP + ROW_HEIGHT + NO_PACKS_NOTE_GAP;
        for (FormattedCharSequence line : this.font.split(note, this.listWidth)) {
            graphics.drawCenteredString(this.font, line, MARGIN + this.listWidth / 2, y, color);
            y += PROBLEM_LINE_HEIGHT;
        }
    }

    private void renderPackRows(GuiGraphics graphics) {
        String selected = AvelRuntimeManager.get().selectedPackName();
        graphics.enableScissor(MARGIN, LIST_TOP, MARGIN + this.listWidth, this.packListBottom);
        for (int i = 0; i < this.rows.size(); i++) {
            int y = LIST_TOP + i * ROW_HEIGHT - (int) this.scroll;
            boolean isVisible = y + ROW_HEIGHT > LIST_TOP && y < this.packListBottom;
            if (isVisible) this.renderPackRow(graphics, this.rows.get(i), y, selected, i == this.focusedIndex);
        }
        graphics.disableScissor();
    }

    private void renderPackRow(GuiGraphics graphics, PackRow row, int y, String selected, boolean isFocused) {
        int rowX = MARGIN + ROW_INSET;
        int rowWidth = this.listWidth - ROW_INSET;
        boolean isSelected = Objects.equals(row.packName(), selected);
        renderRowBackground(graphics, PALETTE, rowX, y, rowWidth, ROW_HEIGHT, isFocused);
        if (isSelected) renderRowMarker(graphics, PALETTE, rowX, y, ROW_HEIGHT);
        Component status = isSelected ? this.loadStatus(row) : null;
        int statusWidth = status == null ? 0 : this.renderValue(graphics, rowX + rowWidth, y, status, rowWidth / 2, color(MUTED));
        int linkWidth = this.isConvertible(row) ? this.renderConvertLink(graphics, rowX + rowWidth - statusWidth, y, rowWidth / 2) : 0;
        this.renderLabel(graphics, rowX, y, rowWidth, row.label(), isSelected ? color(ACCENT) : color(TEXT), statusWidth + linkWidth);
    }

    private boolean isConvertible(PackRow row) {
        return this.seenPack != null && !this.seenPack.isNative() && this.seenPack.name().equals(row.packName());
    }

    private int renderConvertLink(GuiGraphics graphics, int right, int y, int maxWidth) {
        Component label = Component.translatable(this.isConverting ? "avel.packs.converting" : "avel.packs.convert");
        int linkWidth = this.renderLink(graphics, right, y, label, maxWidth, !this.isConverting);
        this.convertLinkLeft = right - linkWidth;
        this.convertLinkRight = right;
        return linkWidth;
    }

    private Component loadStatus(PackRow row) {
        if (row.isOff()) return null;
        if (this.seenPack != null && row.packName().equals(this.seenPack.name())) {
            return Component.translatable("avel.packs.active");
        }
        if (this.seenProblems.isEmpty()) return Component.translatable("avel.packs.loading");
        return Component.translatable("avel.packs.failed").withStyle(style -> style.withColor(color(ERROR)));
    }

    private void renderProblems(GuiGraphics graphics, int mouseX, int mouseY) {
        if (this.panelLines.isEmpty()) return;
        Component label = Component.translatable("avel.packs.problems", this.panelLines.size());
        this.renderLabel(graphics, MARGIN, this.problemsTop, this.width - 2 * MARGIN, label, color(ERROR), this.copyButton.getWidth());
        this.problemsPanel.render(graphics, mouseX, mouseY);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ int button = event.button();
//#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
//#endif
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        boolean isLeftClick = button == InputConstants.MOUSE_BUTTON_LEFT;
        if (isLeftClick && this.problemsPanel.mouseClicked(mouseX, mouseY, this.isShiftDown())) return true;
        if (isLeftClick && isOverScrollbar(mouseX, mouseY, MARGIN + this.listWidth + MARGIN, LIST_TOP, this.packListBottom)) {
            return this.startScrollbarDrag(mouseY, y -> this.scroll = scrollAt(y, LIST_TOP, this.packListBottom, this.contentHeight()));
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !this.isOverPackList(mouseX, mouseY)) return false;
        int index = this.rowIndexAt(mouseY);
        if (index < 0) return false;
        this.focusedIndex = index;
        this.setFocused(null);
        this.playClickSound();
        PackRow row = this.rows.get(index);
        boolean isOverConvertLink = mouseX >= this.convertLinkLeft && mouseX < this.convertLinkRight;
        if (this.isConvertible(row) && isOverConvertLink) {
            if (!this.isConverting) this.convertToAvsl(row);
            return true;
        }
        this.select(row);
        return true;
    }

    private int rowIndexAt(double mouseY) {
        int index = (int) ((mouseY - LIST_TOP + this.scroll) / ROW_HEIGHT);
        return index >= 0 && index < this.rows.size() ? index : -1;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        int index = this.isOverPackList(mouseX, mouseY) ? this.rowIndexAt(mouseY) : -1;
        if (index >= 0) this.focusedIndex = index;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    protected boolean rowKeyPressed(int keyCode, boolean isShift, boolean isControl) {
        if (this.problemsPanel.isFocused()) return false;
        boolean isNext = ChaosRowKeys.isNext(keyCode, isShift);
        if (isNext || ChaosRowKeys.isPrevious(keyCode, isShift)) {
            this.focusedIndex = ChaosRowKeys.move(this.focusedIndex, this.rows.size(), isNext ? 1 : -1, index -> true);
            if (this.focusedIndex != ChaosRowKeys.NO_FOCUS) {
                this.scroll = ChaosRowKeys.scrollToShow(this.scroll, this.focusedIndex * ROW_HEIGHT, this.packListBottom - LIST_TOP, this.maxScroll());
            }
            return true;
        }
        if (this.focusedIndex == ChaosRowKeys.NO_FOCUS || this.getFocused() != null || !ChaosRowKeys.isActivate(keyCode)) {
            return false;
        }
        this.playClickSound();
        this.select(this.rows.get(this.focusedIndex));
        return true;
    }

    private boolean isOverPackList(double mouseX, double mouseY) {
        return mouseY >= LIST_TOP && mouseY < this.packListBottom && mouseX >= MARGIN + ROW_INSET && mouseX < MARGIN + this.listWidth;
    }

    private void select(PackRow row) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!Objects.equals(row.packName(), manager.selectedPackName())) manager.selectPack(row.packName());
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
//#else
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
//#endif
        if (this.problemsPanel.isDragging()) return true;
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
        this.problemsPanel.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyPressed(KeyEvent event) {
        //$$ int keyCode = event.key();
//#else
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
//#endif
        boolean isCopy = Screen.isCopy(keyCode);
        boolean isSelectAll = Screen.isSelectAll(keyCode);
        if (this.problemsPanel.isFocused() && isCopy) {
            this.minecraft.keyboardHandler.setClipboard(this.problemsPanel.hasSelection() ? this.problemsPanel.selectedText() : this.problemsPanel.text());
            return true;
        }
        if (this.problemsPanel.isFocused() && isSelectAll) {
            this.problemsPanel.selectAll();
            return true;
        }
//#if MC >= 26.3
        //$$ return super.keyPressed(event);
//#else
        return super.keyPressed(keyCode, scanCode, modifiers);
//#endif
    }

    private boolean isShiftDown() {
//#if MC >= 26.3
        //$$ return this.minecraft.hasShiftDown();
//#else
        return hasShiftDown();
//#endif
    }

    @Override
    public void onClose() {
        super.onClose();
        this.onReturnToParent.run();
    }

    private int contentHeight() {
        return this.rows.size() * ROW_HEIGHT;
    }

    private double maxScroll() {
        return Math.max(0, this.contentHeight() - (this.packListBottom - LIST_TOP));
    }

    private void openPackFolder() {
        Path directory = AvelRuntimeManager.get().shaderpacksDirectory();
        try {
            Files.createDirectories(directory);
        } catch (IOException exception) {
            Avel.LOGGER.warn("Could not create shader pack folder {}", directory, exception);
            return;
        }
//#if MC >= 26.3
        //$$ Blaze3D.openPath(directory);
//#else
        Util.getPlatform().openFile(directory.toFile());
//#endif
    }

    /** An older conversion is replaced outright, since this Avel no longer loads it; a current one may hold the player's edits. */
    private void convertToAvsl(PackRow row) {
        Path pack = AvelRuntimeManager.get().shaderpacksDirectory().resolve(row.packName());
        Path output = AvelPackConverter.outputFolder(pack);
        if (!Files.exists(output) || AvelPackConverter.isOutdated(output)) {
            this.convertToAvsl(pack, output);
            return;
        }
        Component title = Component.translatable("avel.packs.replace_conversion", output.getFileName().toString());
        this.minecraft.setScreen(new ConfirmScreen(isReplacing -> this.confirmReplace(isReplacing, pack, output), title, Component.translatable("avel.packs.replace_conversion.detail"), Component.translatable("avel.packs.replace_conversion.replace"), CommonComponents.GUI_CANCEL));
    }

    private void confirmReplace(boolean isReplacing, Path pack, Path output) {
        this.minecraft.setScreen(this);
        if (isReplacing) this.convertToAvsl(pack, output);
    }

    private void convertToAvsl(Path pack, Path output) {
        this.isConverting = true;
        this.conversionError = null;
        this.conversionLeftOut = List.of();
        this.rebuildWidgets();
        Map<String, Integer> biomes = AvelGraphRuntime.biomeConstants();
        CompletableFuture.supplyAsync(() -> this.convert(pack, output, biomes)).whenComplete((saved, failure) -> this.minecraft.execute(() -> this.finishConversion(pack, saved, failure)));
    }

    private AvelPackConverter.Saved convert(Path pack, Path output, Map<String, Integer> biomes) {
        try {
            return AvelPackConverter.convert(pack, output, biomes, (step, done, total) -> this.conversionProgress = new ConversionProgress(step, done, total));
        } catch (Exception exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }
    }

    private void finishConversion(Path pack, AvelPackConverter.Saved saved, Throwable failure) {
        this.isConverting = false;
        this.conversionProgress = null;
        if (failure != null) {
            Avel.LOGGER.warn("Could not convert {} to AVSL", pack, failure);
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            this.conversionError = Component.translatable("avel.packs.convert_failed", String.valueOf(cause.getMessage())).withStyle(style -> style.withColor(color(ERROR)));
        } else {
            this.conversionLeftOut = leftOutLines(saved.report());
            AvelRuntimeManager.get().selectPack(saved.folder().getFileName().toString());
        }
        this.rebuildWidgets();
    }

    /** A partial conversion names the programs it left out, then the reasons, above the load problems of the converted pack. */
    private static List<String> leftOutLines(AvelPackConverter.Report report) {
        if (report.leftOut().isEmpty()) return List.of();
        List<String> lines = new ArrayList<>();
        if (!report.missing().isEmpty()) lines.add(Component.translatable("avel.packs.converted_missing", String.join(", ", report.missing())).getString());
        lines.add(Component.translatable("avel.packs.converted_partly", report.converted(), report.programs(), String.join(", ", report.leftOut())).getString());
        lines.addAll(report.problems());
        return lines;
    }

    private record ConversionProgress(AvelPackConverter.Step step, int done, int total) {
        double fraction() {
            double stepFraction = (double) this.done / this.total;
            return switch (this.step) {
                case READING -> 0.0;
                case PROGRAMS -> 0.05 + 0.75 * stepFraction;
                case MODULES -> 0.8;
                case WRITING -> 0.85 + 0.15 * stepFraction;
            };
        }

        Component label() {
            String key = "avel.packs.converting." + this.step.name().toLowerCase(Locale.ROOT);
            return Component.translatable(key, this.done + 1, this.total);
        }
    }

    private record PackRow(String packName) {
        static final PackRow OFF = new PackRow(null);

        static Component labelOf(String packName) {
            return packName == null ? Component.translatable("avel.packs.off") : Component.literal(packName);
        }

        boolean isOff() {
            return this.packName == null;
        }

        Component label() {
            return labelOf(this.packName);
        }
    }

//#if MC >= 1.21.1
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.problemsPanel.isOver(mouseX, mouseY)) {
            this.problemsPanel.mouseScrolled(scrollX, scrollY, this.isShiftDown());
            return true;
        }
        this.scroll = Mth.clamp(this.scroll - scrollY * SCROLL_STEP, 0.0, this.maxScroll());
        return true;
    }
//#else
    //$$ @Override
    //$$ public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        //$$ if (this.problemsPanel.isOver(mouseX, mouseY)) {
            //$$ this.problemsPanel.mouseScrolled(0.0, delta, this.isShiftDown());
            //$$ return true;
        //$$ }
        //$$ this.scroll = Mth.clamp(this.scroll - delta * SCROLL_STEP, 0.0, this.maxScroll());
        //$$ return true;
    //$$ }
//#endif
}
