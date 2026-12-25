package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_DARK;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_LIGHT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ERROR;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HOVER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ROW;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.gui.menu.AvelMenuPainter;
import dev.elifian.avel.common.gui.option.AvelOptionSearch;
import dev.elifian.avel.common.gui.option.AvelOptionsState;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.Row;
import dev.elifian.avel.common.gui.screen.AvelOptionRows.SliderRow;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.core.screen.ChaosFlatButton;
import dev.elifian.chaoslib.core.screen.ChaosRowKeys;
import dev.elifian.chaoslib.core.screen.ChaosTextEffects;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

public class AvelOptionsScreen extends AvelStyledScreen {
    private static final String TITLE_KEY = "avel.options.title";
    private static final String NO_PACK_KEY = "avel.options.no_pack";
    private static final String SEARCH_HINT_KEY = "avel.options.search";
    private static final String NO_RESULTS_KEY = "avel.options.search.empty";
    private static final String APPLY_KEY = "avel.options.apply";
    private static final String UNDO_KEY = "avel.options.undo";
    private static final String RESET_KEY = "avel.options.reset";
    private static final String PREVIEW_KEY = "avel.screen.preview";
    private static final String PREVIEW_CLOSE_KEY = "avel.options.preview.close";
    private static final String MAIN_PAGE = "main";
    private static final Component CLEAR_SEARCH_LABEL = Component.literal("\u00D7");
    private static final double MOUSE_SPEED_SCALE = 0.6;
    private static final double MOUSE_SPEED_BASE = 0.2;
    private static final double MOUSE_SPEED_CUBE_SCALE = 8.0;

    private static final int FONT_GLYPH_HEIGHT = 8;
    private static final int SEARCH_BAR_HEIGHT = 20;
    private static final int SEARCH_TEXT_TOP = (SEARCH_BAR_HEIGHT - FONT_GLYPH_HEIGHT) / 2;
    private static final int SEARCH_TEXT_HEIGHT = SEARCH_BAR_HEIGHT - 2 * SEARCH_TEXT_TOP;
    private static final int SEARCH_MAX_LENGTH = 128;
    private static final int CLEAR_SEARCH_BUTTON_WIDTH = SEARCH_BAR_HEIGHT;
    private static final int CONTENT_TOP = SEARCH_BAR_HEIGHT + MARGIN;
    private static final int PAGE_LIST_MIN_WIDTH = 90;
    private static final int PAGE_LIST_MAX_WIDTH = 220;
    private static final int PAGE_LIST_MAX_SHARE_OF_SCREEN_WIDTH = 3;
    private static final int PAGE_HEADER_TOP = 2;
    private static final int PAGE_HEADER_HEIGHT = 27;
    private static final int PACK_NAME_TEXT_TOP = 4;
    private static final int SCREEN_TITLE_TEXT_TOP = 15;
    private static final int PAGES_TOP = PAGE_HEADER_TOP + PAGE_HEADER_HEIGHT;
    private static final int PAGE_TEXT_PADDING = 8;
    private static final int PAGE_END_PADDING = 14;
    private static final int PAGE_INDENT_PER_DEPTH = 8;
    private static final int ROW_TEXT_TOP = 4;
    private static final int SELECTION_BAR_WIDTH = 3;
    private static final int NO_RESULTS_TEXT_TOP = ROW_HEIGHT + SECTION_GAP + ROW_TEXT_TOP;
    private static final int BOTTOM_BUTTON_COUNT = 4;
    private static final int MARGINS_AROUND_BOTTOM_BUTTONS = BOTTOM_BUTTON_COUNT + 1;
    private static final int DONE_BUTTON_SLOT = 0;
    private static final int APPLY_BUTTON_SLOT = 1;
    private static final int UNDO_BUTTON_SLOT = 2;
    private static final int RESET_BUTTON_SLOT = 3;
    private static final int PREVIEW_ROWS_MIN_WIDTH = 240;
    private static final int PREVIEW_ROWS_SHARE_OF_SCREEN_WIDTH = 3;
    private static final long PREVIEW_APPLY_DELAY_MILLIS = 250L;

    private final AvelOptionsState state;
    private final Component packHeading;
    private final AvelOptionRowList rowList;
    private final AvelOptionHighlight revealHighlight = new AvelOptionHighlight();
    private AvelOptionPageTree pageTree;
    private AvelOptionPage openPage;
    private String query = "";
    private List<String> queryWords = List.of();
    private int pageListWidth;
    private ListArea rowArea;
    private double rowScroll;
    private double pageListScroll;
    private int focusedIndex = ChaosRowKeys.NO_FOCUS;
    private SliderRow draggedSlider;
    private EditBox searchBox;
    private ChaosFlatButton undoButton;
    private ChaosFlatButton applyButton;
    private ChaosFlatButton resetButton;
    private boolean isLivePreview;
    private long previewApplyAtMillis;
    private int panelRight;
    private boolean isTurningCamera;
    private double turnStartCursorX;
    private double turnStartCursorY;

    public AvelOptionsScreen(Screen parent) {
        super(Component.translatable(TITLE_KEY), parent);
        AvelPack pack = AvelRuntimeManager.get().loadedPack();
        this.state = pack == null ? null : new AvelOptionsState(pack);
        this.packHeading = pack == null ? null : Component.literal(pack.name());
        this.rowList = pack == null ? null : new AvelOptionRowList(this, this.state, this.packHeading);
        if (this.hasPack()) this.loadPageTreeKeepingOpenPage();
    }

    public static boolean isLivePreviewOpen() {
        return Minecraft.getInstance().screen instanceof AvelOptionsScreen screen && screen.isLivePreview;
    }

    @Override
    public void tick() {
//#if MC < 1.21.1
        //$$ if (this.searchBox != null) this.searchBox.tick();
//#endif
        boolean isApplyDue = this.isLivePreview && this.draggedSlider == null && ChaosClock.millis() >= this.previewApplyAtMillis && this.state.hasPendingChanges();
        if (isApplyDue) this.applyPendingChanges();
    }

    @Override
    protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.hasPack()) {
            this.renderNoPackMessage(graphics);
            return;
        }
        this.renderSearchBar(graphics, mouseX, mouseY, partialTick);
        this.renderPageList(graphics, mouseX, mouseY);
        this.renderRowList(graphics, mouseX, mouseY);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyPressed(KeyEvent event) {
        //$$ int keyCode = event.key();
//#else
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
//#endif
        boolean shouldEscapeClearSearch = keyCode == InputConstants.KEY_ESCAPE && this.searchBox != null && this.hasSearchText();
        if (shouldEscapeClearSearch) {
            this.searchBox.setValue("");
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE && this.isLivePreview && !this.entry.isOpen()) {
            this.toggleLivePreview();
            return true;
        }
        KeyMapping movementKey = this.movementKey(keyCode, scanCode);
        if (movementKey != null) {
            movementKey.setDown(true);
            return true;
        }
//#if MC >= 26.3
        //$$ return super.keyPressed(event);
//#else
        return super.keyPressed(keyCode, scanCode, modifiers);
//#endif
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyReleased(KeyEvent event) {
//#else
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
//#endif
        KeyMapping movementKey = this.movementKey(keyCode, scanCode);
        if (movementKey != null) {
            movementKey.setDown(false);
            return true;
        }
//#if MC >= 26.3
        //$$ return super.keyReleased(event);
//#else
        return super.keyReleased(keyCode, scanCode, modifiers);
//#endif
    }

    @Override
    public boolean isPauseScreen() {
        return !this.isLivePreview;
    }

    @Override
    AvelMenuScreen menuScreen() {
        return AvelMenuScreen.OPTIONS;
    }

    @Override
    String menuOptionValue(String name) {
        return this.hasPack() ? this.state.value(name) : null;
    }

    @Override
    String menuPage() {
        if (this.openPage == null) return null;
        String screenKey = this.openPage.screenKey();
        return screenKey.equals(AvelOptionPageTree.MAIN_SCREEN_KEY) ? MAIN_PAGE : screenKey;
    }

    @Override
    boolean showsWorld() {
        return super.showsWorld() || this.isLivePreview;
    }

    @Override
    int panelRight() {
        return this.isLivePreview ? this.panelRight : 0;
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
        if (!this.hasPack()) return false;
        if (mouseY < SEARCH_BAR_HEIGHT && mouseX < this.panelRight) return this.clickSearchBar(mouseX, mouseY);
        if (this.isLivePreview && mouseX >= this.panelRight) {
            this.stopTypingIntoSearch();
            this.startTurningCamera();
            return true;
        }
        this.stopTypingIntoSearch();
        if (mouseY < CONTENT_TOP) return false;
        if (isOverScrollbar(mouseX, mouseY, this.rowArea.right() + MARGIN, this.rowArea.top(), this.rowArea.bottom())) {
            return this.startScrollbarDrag(mouseY,
                    y -> this.rowScroll = scrollAt(y, this.rowArea.top(), this.rowArea.bottom(), this.rowList.contentHeight()));
        }
        if (mouseX < this.pageListWidth) return this.clickPageList(mouseY);
        return this.clickRowList(mouseX, mouseY, button);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        //$$ double mouseX = event.x();
//#else
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
//#endif
        if (this.draggedSlider != null) {
            this.draggedSlider.dragTo(mouseX, this.rowArea.right());
            return true;
        }
        if (this.isTurningCamera && this.minecraft.player != null) {
            this.turnCamera(dragX, dragY);
            return true;
        }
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
        this.stopTurningCamera();
        if (this.draggedSlider != null) {
            this.draggedSlider = null;
            return true;
        }
//#if MC >= 26.3
        //$$ return super.mouseReleased(mouseX, mouseY, button);
//#else
        return super.mouseReleased(mouseX, mouseY, button);
//#endif
    }

    @Override
    public void onClose() {
        this.stopTurningCamera();
        KeyMapping.releaseAll();
        if (this.hasPack() && this.state.hasPendingChanges()) this.state.apply();
        super.onClose();
    }

    @Override
    protected void init() {
        if (this.hasPack() && this.state.refreshLanguage()) this.loadPageTreeKeepingOpenPage();
        this.pageListWidth = this.measurePageListWidth();
        this.panelRight = this.isLivePreview ? Math.min(this.width, this.pageListWidth + this.previewRowsWidth()) : this.width;
        this.rowArea = new ListArea(this.pageListWidth, CONTENT_TOP, this.panelRight - MARGIN - SCROLLBAR_SPACE, this.listBottom());
        int buttonWidth = this.bottomButtonWidth();
        this.addBottomButton(DONE_BUTTON_SLOT, buttonWidth, CommonComponents.GUI_DONE, this::onClose);
        if (!this.hasPack()) return;
        this.addUnrenderedSearchBox();
        this.applyButton = this.addBottomButton(APPLY_BUTTON_SLOT, buttonWidth, Component.translatable(APPLY_KEY), this::applyPendingChanges);
        this.undoButton = this.addBottomButton(UNDO_BUTTON_SLOT, buttonWidth, Component.translatable(UNDO_KEY), this::undoPendingChanges);
        this.resetButton = this.addBottomButton(RESET_BUTTON_SLOT, buttonWidth, Component.translatable(RESET_KEY), this::resetToDefaults);
        this.rebuildRows();
        this.updatePendingChangeButtons();
    }

    void renderRevealHighlight(GuiGraphics graphics, String optionName, int x, int y, int width) {
        this.revealHighlight.render(graphics, optionName, x, y, width, ROW_HEIGHT);
    }

    @Override
    protected boolean rowKeyPressed(int keyCode, boolean isShift, boolean isControl) {
        if (!this.hasPack() || this.rowArea == null) return false;
        boolean isNext = ChaosRowKeys.isNext(keyCode, isShift);
        boolean isPrevious = ChaosRowKeys.isPrevious(keyCode, isShift);
        if (this.getFocused() == this.searchBox) {
            if (!isNext) return false;
            this.setFocused(null);
        }
        if (isNext || isPrevious) {
            this.moveFocus(isNext ? 1 : -1);
            return true;
        }
        Row row = this.focusedRow();
        if (row == null || this.getFocused() != null) return false;
        int direction = ChaosRowKeys.stepDirection(keyCode);
        if (direction != 0) return row.step(direction, ChaosRowKeys.stepCount(isControl));
        return ChaosRowKeys.isActivate(keyCode) && row.activate();
    }

    @Override
    protected void applyEntry(Object owner, String text) {
        if (owner instanceof SliderRow row) row.applyTyped(text);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        Row row = this.hasPack() && this.rowArea != null && !this.entry.isOpen() ? this.rowUnder(mouseX, mouseY) : null;
        if (row != null && row.isFocusable()) this.focusedIndex = this.rowList.rows().indexOf(row);
        super.mouseMoved(mouseX, mouseY);
    }

    private Row rowUnder(double mouseX, double mouseY) {
        if (mouseY < this.rowArea.top() || mouseY >= this.rowArea.bottom() || mouseX >= this.rowArea.right()) {
            return null;
        }
        Row row = this.rowList.findRowAt(mouseY - this.rowArea.top() + this.rowScroll);
        return row != null && mouseX >= this.rowArea.left() + row.leftInset() ? row : null;
    }

    private Row focusedRow() {
        return this.focusedIndex == ChaosRowKeys.NO_FOCUS ? null : this.rowList.rows().get(this.focusedIndex);
    }

    private void moveFocus(int direction) {
        List<Row> rows = this.rowList.rows();
        this.focusedIndex = ChaosRowKeys.move(this.focusedIndex, rows.size(), direction, index -> rows.get(index).isFocusable());
        Row row = this.focusedRow();
        if (row != null) {
            this.rowScroll = ChaosRowKeys.scrollToShow(this.rowScroll, row.contentTop, this.rowArea.height(), this.maxRowScroll());
        }
    }

    void setOptionValue(String name, String value) {
        this.state.set(name, value);
        this.updatePendingChangeButtons();
    }

    void selectProfile(String profileName) {
        this.state.selectProfile(profileName);
        this.rebuildRows();
        this.updatePendingChangeButtons();
    }

    void startDragging(SliderRow slider) {
        this.draggedSlider = slider;
    }

    void openLinkedPage(String screenKey) {
        AvelOptionPage page = this.pageTree.findPage(screenKey);
        if (page != null) this.openPage(page);
    }

    void revealOption(AvelOptionPage page, String optionName) {
        this.openPage(page);
        this.revealHighlight.start(optionName);
        Row row = this.rowList.findOptionRow(optionName);
        if (row != null) this.centerRowInView(row);
    }

    private boolean hasPack() {
        return this.state != null;
    }

    private void loadPageTreeKeepingOpenPage() {
        String openScreenKey = this.openPage == null ? AvelOptionPageTree.MAIN_SCREEN_KEY : this.openPage.screenKey();
        this.pageTree = new AvelOptionPageTree(this.state);
        this.openPage = this.pageTree.findPageOrMainPage(openScreenKey);
    }

    private int measurePageListWidth() {
        int screenShareLimit = this.width / PAGE_LIST_MAX_SHARE_OF_SCREEN_WIDTH;
        int maxWidth = Mth.clamp(screenShareLimit, PAGE_LIST_MIN_WIDTH, PAGE_LIST_MAX_WIDTH);
        return Mth.clamp(this.widestPageEntryWidth(), PAGE_LIST_MIN_WIDTH, maxWidth);
    }

    private int previewRowsWidth() {
        return Math.max(PREVIEW_ROWS_MIN_WIDTH, this.width / PREVIEW_ROWS_SHARE_OF_SCREEN_WIDTH);
    }

    @Override
    void togglePreview() {
        this.toggleLivePreview();
    }

    private void toggleLivePreview() {
        this.isLivePreview = !this.isLivePreview;
        this.stopTurningCamera();
        KeyMapping.releaseAll();
        this.rebuildWidgets();
    }

    private void startTurningCamera() {
        this.isTurningCamera = true;
        this.turnStartCursorX = this.minecraft.mouseHandler.xpos();
        this.turnStartCursorY = this.minecraft.mouseHandler.ypos();
        Window window = this.minecraft.getWindow();
//#if MC >= 26.3
        //$$ InputConstants.grabMouse(window, this.turnStartCursorX, this.turnStartCursorY);
//#else
        InputConstants.grabOrReleaseMouse(window.getWindow(), InputConstants.CURSOR_DISABLED, this.turnStartCursorX, this.turnStartCursorY);
//#endif
    }

    private void stopTurningCamera() {
        if (!this.isTurningCamera) return;
        this.isTurningCamera = false;
        Window window = this.minecraft.getWindow();
//#if MC >= 26.3
        //$$ InputConstants.releaseMouse(window, this.turnStartCursorX, this.turnStartCursorY);
//#else
        InputConstants.grabOrReleaseMouse(window.getWindow(), InputConstants.CURSOR_NORMAL, this.turnStartCursorX, this.turnStartCursorY);
//#endif
    }

    private void turnCamera(double dragX, double dragY) {
        Options options = this.minecraft.options;
        double speed = options.sensitivity().get() * MOUSE_SPEED_SCALE + MOUSE_SPEED_BASE;
        double turnPerPixel = speed * speed * speed * MOUSE_SPEED_CUBE_SCALE;
        double pixelsPerGuiUnit = this.minecraft.getWindow().getGuiScale();
        double pitchSign = options.invertYMouse().get() ? -1.0 : 1.0;
        this.minecraft.player.turn(dragX * pixelsPerGuiUnit * turnPerPixel, dragY * pixelsPerGuiUnit * turnPerPixel * pitchSign);
    }

//#if MC >= 26.3
    //$$ private KeyMapping movementKey(KeyEvent event) {
//#else
    private KeyMapping movementKey(int keyCode, int scanCode) {
//#endif
        if (!this.isLivePreview || this.entry.isOpen() || this.getFocused() == this.searchBox) return null;
        Options options = this.minecraft.options;
        KeyMapping[] movementKeys = {options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keyShift, options.keySprint};
        for (KeyMapping key : movementKeys) {
            if (key.matches(keyCode, scanCode)) return key;
        }
        return null;
    }

    private int widestPageEntryWidth() {
        if (this.pageTree == null) return 0;
        int widest = 0;
        for (AvelOptionPage page : this.pageTree.pages()) {
            int entryWidth = pageTitleIndent(page) + this.font.width(page.title()) + PAGE_END_PADDING;
            widest = Math.max(widest, entryWidth);
        }
        return widest;
    }

    private static int pageTitleIndent(AvelOptionPage page) {
        return PAGE_TEXT_PADDING + page.depth() * PAGE_INDENT_PER_DEPTH;
    }

    private int bottomButtonWidth() {
        int panelWidth = this.isLivePreview ? this.panelRight : this.width - this.pageListWidth;
        int availableWidth = panelWidth - MARGINS_AROUND_BOTTOM_BUTTONS * MARGIN;
        return Math.min(BUTTON_WIDTH, availableWidth / BOTTOM_BUTTON_COUNT);
    }

    private ChaosFlatButton addBottomButton(int slotFromRight, int buttonWidth, Component label, Runnable action) {
        int left = this.panelRight - MARGIN - buttonWidth - slotFromRight * (buttonWidth + MARGIN);
        return this.addRenderableWidget(new ChaosFlatButton(left, this.buttonTop(), buttonWidth, BUTTON_HEIGHT, label, action));
    }

    private void addUnrenderedSearchBox() {
        Component hint = Component.translatable(SEARCH_HINT_KEY);
        int searchWidth = this.clearSearchButtonLeft() - 2 * MARGIN;
        this.searchBox = new EditBox(this.font, MARGIN, SEARCH_TEXT_TOP, searchWidth, SEARCH_TEXT_HEIGHT, hint);
        this.searchBox.setBordered(false);
        this.searchBox.setMaxLength(SEARCH_MAX_LENGTH);
        this.searchBox.setTextColor(color(TEXT));
        this.searchBox.setHint(hint.copy().withStyle(style -> style.withColor(color(MUTED))));
        this.searchBox.setValue(this.query);
        this.searchBox.setResponder(this::updateSearch);
        this.addWidget(this.searchBox);
    }

    private void applyPendingChanges() {
        this.state.apply();
        this.updatePendingChangeButtons();
    }

    private void undoPendingChanges() {
        this.state.undo();
        this.rebuildRows();
        this.updatePendingChangeButtons();
    }

    private void resetToDefaults() {
        this.state.reset();
        this.rebuildRows();
        this.updatePendingChangeButtons();
    }

    private void updateSearch(String text) {
        this.query = text;
        List<String> words = AvelOptionSearch.splitIntoWords(text);
        if (words.equals(this.queryWords)) return;
        this.queryWords = words;
        this.rowScroll = 0.0;
        this.focusedIndex = ChaosRowKeys.NO_FOCUS;
        this.rebuildRows();
    }

    private boolean isSearching() {
        return !this.queryWords.isEmpty();
    }

    private boolean hasSearchText() {
        return !this.searchBox.getValue().isEmpty();
    }

    private void rebuildRows() {
        this.draggedSlider = null;
        this.entry.close();
        if (this.isSearching()) this.rowList.showSearchResults(this.pageTree, this.queryWords);
        else this.rowList.showPage(this.pageTree, this.openPage);
        this.rowScroll = Mth.clamp(this.rowScroll, 0.0, this.maxRowScroll());
        boolean isFocusKept = this.focusedIndex < this.rowList.rows().size() && this.focusedRow() != null && this.focusedRow().isFocusable();
        if (!isFocusKept) this.focusedIndex = ChaosRowKeys.NO_FOCUS;
    }

    private void updatePendingChangeButtons() {
        boolean hasPendingChanges = this.state.hasPendingChanges();
        this.applyButton.active = hasPendingChanges;
        this.undoButton.active = hasPendingChanges;
        this.resetButton.active = this.state.hasNonDefaultValues();
        this.previewApplyAtMillis = ChaosClock.millis() + PREVIEW_APPLY_DELAY_MILLIS;
    }

    private void openPage(AvelOptionPage page) {
        if (page == this.openPage && !this.isSearching()) return;
        this.endSearch();
        this.openPage = page;
        this.rowScroll = 0.0;
        this.focusedIndex = ChaosRowKeys.NO_FOCUS;
        this.rebuildRows();
        this.scrollPageListToShow(page);
    }

    private void endSearch() {
        if (this.query.isEmpty()) return;
        this.query = "";
        this.queryWords = List.of();
        this.searchBox.setValue("");
    }

    private void scrollPageListToShow(AvelOptionPage page) {
        int pageTop = PAGES_TOP + this.pageTree.pages().indexOf(page) * ROW_HEIGHT;
        int visibleHeight = this.pageListVisibleHeight();
        boolean isAboveView = pageTop < this.pageListScroll;
        boolean isBelowView = pageTop + ROW_HEIGHT > this.pageListScroll + visibleHeight;
        if (isAboveView || isBelowView) {
            this.pageListScroll = Mth.clamp(pageTop - visibleHeight / 2.0, 0.0, this.maxPageListScroll());
        }
    }

    private void centerRowInView(Row row) {
        double visibleHeight = this.rowArea.height();
        double centeredScroll = row.contentTop - (visibleHeight - ROW_HEIGHT) / 2.0;
        this.rowScroll = Mth.clamp(centeredScroll, 0.0, this.maxRowScroll());
    }

    private double maxRowScroll() {
        return Math.max(0, this.rowList.contentHeight() - this.rowArea.height());
    }

    private int pageListVisibleHeight() {
        return this.height - CONTENT_TOP;
    }

    private int pageListContentHeight() {
        return PAGES_TOP + this.pageTree.pages().size() * ROW_HEIGHT + MARGIN;
    }

    private double maxPageListScroll() {
        return Math.max(0, this.pageListContentHeight() - this.pageListVisibleHeight());
    }

    private void renderNoPackMessage(GuiGraphics graphics) {
        Component message = Component.translatable(NO_PACK_KEY);
        int textTop = this.height / 2 - FONT_GLYPH_HEIGHT / 2;
        graphics.drawCenteredString(this.font, message, this.width / 2, textTop, color(ERROR));
    }

    private void renderSearchBar(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.panelRight, SEARCH_BAR_HEIGHT, color(HEADER));
//#if MC >= 26.3
        //$$ this.searchBox.extractRenderState(graphics, mouseX, mouseY, partialTick);
//#else
        this.searchBox.render(graphics, mouseX, mouseY, partialTick);
//#endif
        if (this.hasSearchText()) this.renderClearSearchButton(graphics, mouseX, mouseY);
        if (this.canPreview()) this.renderPreviewToggle(graphics, mouseX, mouseY);
    }

    private void renderClearSearchButton(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = this.clearSearchButtonLeft();
        if (this.isOverClearSearchButton(mouseX, mouseY)) {
            graphics.fill(left, 0, left + CLEAR_SEARCH_BUTTON_WIDTH, SEARCH_BAR_HEIGHT, color(HOVER));
        }
        int centerX = left + CLEAR_SEARCH_BUTTON_WIDTH / 2;
        graphics.drawCenteredString(this.font, CLEAR_SEARCH_LABEL, centerX, SEARCH_TEXT_TOP, color(TEXT));
    }

    private void renderPreviewToggle(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = this.previewToggleLeft();
        if (this.isOverPreviewToggle(mouseX, mouseY)) {
            graphics.fill(left, 0, this.panelRight, SEARCH_BAR_HEIGHT, color(HOVER));
        }
        this.renderLink(graphics, this.panelRight, (SEARCH_BAR_HEIGHT - ROW_HEIGHT) / 2, this.previewToggleLabel(), this.panelRight - left, true);
    }

    private Component previewToggleLabel() {
        return withPreviewKey(Component.translatable(this.isLivePreview ? PREVIEW_CLOSE_KEY : PREVIEW_KEY));
    }

    private int previewToggleLeft() {
        if (!this.canPreview()) return this.panelRight;
        return this.panelRight - this.linkWidth(this.previewToggleLabel()) - 2 * PAGE_TEXT_PADDING;
    }

    private boolean isOverPreviewToggle(double mouseX, double mouseY) {
        return mouseX >= this.previewToggleLeft() && mouseX < this.panelRight && mouseY >= 0 && mouseY < SEARCH_BAR_HEIGHT;
    }

    private int clearSearchButtonLeft() {
        return this.previewToggleLeft() - CLEAR_SEARCH_BUTTON_WIDTH;
    }

    private boolean isOverClearSearchButton(double mouseX, double mouseY) {
        return mouseX >= this.clearSearchButtonLeft() && mouseX < this.previewToggleLeft() && mouseY >= 0 && mouseY < SEARCH_BAR_HEIGHT;
    }

    private void renderPageList(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fillGradient(0, CONTENT_TOP, this.pageListWidth, this.height, color(ROW), color(HEADER));
        graphics.enableScissor(0, CONTENT_TOP, this.pageListWidth, this.height);
        int headerTop = CONTENT_TOP + PAGE_HEADER_TOP - (int) this.pageListScroll;
        this.renderPageListHeader(graphics, headerTop);
        int entryTop = headerTop + PAGE_HEADER_HEIGHT;
        for (AvelOptionPage page : this.pageTree.pages()) {
            if (this.isPageEntryVisible(entryTop)) this.renderPageEntry(graphics, page, entryTop, mouseX, mouseY);
            entryTop += ROW_HEIGHT;
        }
        graphics.disableScissor();
    }

    private void renderPageListHeader(GuiGraphics graphics, int headerTop) {
        int textWidth = this.pageListWidth - PAGE_TEXT_PADDING - PAGE_END_PADDING;
        ChaosTextEffects.drawBold(graphics, this.font, this.fitToWidth(this.packHeading, textWidth), PAGE_TEXT_PADDING, headerTop + PACK_NAME_TEXT_TOP, color(ACCENT_LIGHT));
        graphics.drawString(this.font, this.fitToWidth(this.title, textWidth), PAGE_TEXT_PADDING, headerTop + SCREEN_TITLE_TEXT_TOP, color(ACCENT_LIGHT));
    }

    private boolean isPageEntryVisible(int entryTop) {
        return entryTop + ROW_HEIGHT > CONTENT_TOP && entryTop < this.height;
    }

    private void renderPageEntry(GuiGraphics graphics, AvelOptionPage page, int entryTop, int mouseX, int mouseY) {
        int right = this.pageListWidth;
        int entryBottom = entryTop + ROW_HEIGHT;
        boolean isOpen = page == this.openPage;
        boolean isHovered = mouseX >= 0 && mouseX < right && mouseY >= Math.max(entryTop, CONTENT_TOP) && mouseY < entryBottom;
        if (isOpen || isHovered) {
            graphics.fill(0, entryTop, right, entryBottom, isHovered ? color(HOVER) : color(HEADER));
        }
        if (isOpen) graphics.fill(right - SELECTION_BAR_WIDTH, entryTop, right, entryBottom, color(ACCENT_LIGHT));
        int indent = pageTitleIndent(page);
        FormattedCharSequence pageTitle = this.fitToWidth(page.title(), right - indent - PAGE_END_PADDING);
        graphics.drawString(this.font, pageTitle, indent, entryTop + ROW_TEXT_TOP, pageTitleColor(isOpen, isHovered));
    }

    private static int pageTitleColor(boolean isOpen, boolean isHovered) {
        if (isOpen) return color(ACCENT_LIGHT);
        return isHovered ? color(ACCENT) : color(ACCENT_DARK);
    }

    private void renderRowList(GuiGraphics graphics, int mouseX, int mouseY) {
        HoveredRow hoveredRow = this.renderVisibleRows(graphics, mouseX, mouseY);
        AvelMenuPainter.get().hoverOption(hoveredRow == null ? null : hoveredRow.row().optionName());
        if (this.rowList.hasNoSearchResults()) this.renderNoResultsMessage(graphics);
        renderScrollbar(graphics, PALETTE, this.rowArea.right() + MARGIN, this.rowArea.top(), this.rowArea.bottom(), this.rowScroll, this.rowList.contentHeight());
        if (hoveredRow != null) this.renderRowTooltip(graphics, hoveredRow, mouseX);
    }

    private HoveredRow renderVisibleRows(GuiGraphics graphics, int mouseX, int mouseY) {
        HoveredRow hoveredRow = null;
        graphics.enableScissor(this.rowArea.left(), this.rowArea.top(), this.rowArea.right(), this.rowArea.bottom());
        List<Row> rows = this.rowList.rows();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int rowTop = this.rowArea.top() + row.contentTop - (int) this.rowScroll;
            if (!this.rowArea.isRowVisible(rowTop)) continue;
            int rowLeft = this.rowArea.left() + row.leftInset();
            boolean isHovered = this.isRowHovered(row, rowLeft, rowTop, mouseX, mouseY);
            if (isHovered) hoveredRow = new HoveredRow(row, rowTop);
            boolean isLit = i == this.focusedIndex || isHovered && !row.isFocusable();
            row.render(graphics, rowLeft, rowTop, this.rowArea.right() - rowLeft, isLit);
        }
        graphics.disableScissor();
        return hoveredRow;
    }

    private boolean isRowHovered(Row row, int rowLeft, int rowTop, int mouseX, int mouseY) {
        if (this.draggedSlider != null) return this.draggedSlider == row;
        boolean isWithinRowX = mouseX >= rowLeft && mouseX < this.rowArea.right();
        int visibleTop = Math.max(rowTop, this.rowArea.top());
        int visibleBottom = Math.min(rowTop + ROW_HEIGHT, this.rowArea.bottom());
        boolean isWithinVisibleRowY = mouseY >= visibleTop && mouseY < visibleBottom;
        return row.isHoverable() && isWithinRowX && isWithinVisibleRowY;
    }

    private void renderNoResultsMessage(GuiGraphics graphics) {
        int centerX = this.rowArea.left() + this.rowArea.width() / 2;
        graphics.drawCenteredString(this.font, Component.translatable(NO_RESULTS_KEY), centerX, this.rowArea.top() + NO_RESULTS_TEXT_TOP, color(MUTED));
    }

    private void renderRowTooltip(GuiGraphics graphics, HoveredRow hoveredRow, int mouseX) {
        Row row = hoveredRow.row();
        Component description = row.description();
        Component footer = row.footer();
        if (description == null && footer == null) return;
        int rowLeft = this.rowArea.left() + row.leftInset();
        this.renderTooltip(graphics, rowLeft, hoveredRow.top(), this.rowArea.right() - rowLeft, ROW_HEIGHT, this.rowArea.top(), this.rowArea.bottom(), mouseX, description, footer);
    }

    private boolean clickSearchBar(double mouseX, double mouseY) {
        if (this.canPreview() && this.isOverPreviewToggle(mouseX, mouseY)) {
            this.playClickSound();
            this.toggleLivePreview();
            return true;
        }
        if (this.hasSearchText() && this.isOverClearSearchButton(mouseX, mouseY)) {
            this.playClickSound();
            this.searchBox.setValue("");
            return true;
        }
        this.setFocused(this.searchBox);
        return true;
    }

    private void stopTypingIntoSearch() {
        if (this.getFocused() == this.searchBox) this.setFocused(null);
    }

    private boolean clickPageList(double mouseY) {
        double offsetIntoPages = mouseY - CONTENT_TOP + this.pageListScroll - PAGES_TOP;
        int pageIndex = (int) (offsetIntoPages / ROW_HEIGHT);
        List<AvelOptionPage> pages = this.pageTree.pages();
        if (offsetIntoPages < 0.0 || pageIndex >= pages.size()) return false;
        this.playClickSound();
        this.openPage(pages.get(pageIndex));
        return true;
    }

    private boolean clickRowList(double mouseX, double mouseY, int button) {
        if (mouseY >= this.rowArea.bottom() || mouseX >= this.rowArea.right()) return false;
        double contentY = mouseY - this.rowArea.top() + this.rowScroll;
        Row row = this.rowList.findRowAt(contentY);
        if (row == null) return false;
        boolean isRightOfInset = mouseX >= this.rowArea.left() + row.leftInset();
        if (!isRightOfInset) return false;
        if (row.isFocusable()) {
            this.focusedIndex = this.rowList.rows().indexOf(row);
            this.setFocused(null);
        }
        return row.click(mouseX, this.rowArea.right(), button);
    }

    private boolean scrollListUnderMouse(double mouseX, double amount) {
        if (!this.hasPack()) return false;
        if (mouseX < this.pageListWidth) {
            this.pageListScroll = Mth.clamp(this.pageListScroll - amount * SCROLL_STEP, 0.0, this.maxPageListScroll());
        } else {
            this.rowScroll = Mth.clamp(this.rowScroll - amount * SCROLL_STEP, 0.0, this.maxRowScroll());
        }
        return true;
    }

    private record ListArea(int left, int top, int right, int bottom) {
        int width() {
            return this.right - this.left;
        }

        int height() {
            return this.bottom - this.top;
        }

        boolean isRowVisible(int rowTop) {
            return rowTop + ROW_HEIGHT > this.top && rowTop < this.bottom;
        }
    }

    private record HoveredRow(Row row, int top) {
    }

//#if MC >= 1.21.1
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return this.scrollListUnderMouse(mouseX, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
//#else
    //$$ @Override
    //$$ public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        //$$ return this.scrollListUnderMouse(mouseX, delta) || super.mouseScrolled(mouseX, mouseY, delta);
    //$$ }
//#endif
}
