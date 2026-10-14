package dev.elifian.chaoslumen.common.gui.screen;

import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.MUTED;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TEXT;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.ROW_HEIGHT;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.ROW_INSET;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.TICK_BOX_CONTROL_WIDTH;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.color;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.isOverSlider;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.renderRowBackground;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.renderRowMarker;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.renderTickBox;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.sectionHeaderText;
import static dev.elifian.chaoslumen.common.gui.screen.LumenStyledScreen.sliderPosition;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.gui.option.LumenOptionsState;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class LumenOptionRows {
    private static final String RESULT_COUNT_KEY = "chaoslumen.options.search.results";
    private static final String DEFAULT_VALUE_KEY = "chaoslumen.options.default";
    private static final String PROFILE_LABEL_KEY = "chaoslumen.options.profile";
    private static final String PROFILE_TOOLTIP_KEY = "chaoslumen.options.profile.tooltip";
    private static final Component LINK_ARROW = Component.literal(">");
    private static final int HEADER_INSET = 0;
    private static final int NO_CONTROL_WIDTH = 0;
    private static final int NEXT = 1;
    private static final int PREVIOUS = -1;
    private static final Component PROFILE_HINT = Component.translatable("chaoslumen.options.profile.hint");

    private LumenOptionRows() {
    }

    private static boolean isPrimaryClick(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT;
    }

    private static boolean isCycleClick(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT;
    }

    private static int cycleDirection(int button) {
        boolean isBackward = button == InputConstants.MOUSE_BUTTON_RIGHT || Screen.hasShiftDown();
        return isBackward ? PREVIOUS : NEXT;
    }

    private static boolean hasChoice(List<String> candidates) {
        return candidates.size() > 1;
    }

    abstract static class Row {
        final LumenOptionsScreen screen;
        int contentTop;

        Row(LumenOptionsScreen screen) {
            this.screen = screen;
        }

        int leftInset() {
            return ROW_INSET;
        }

        boolean isHoverable() {
            return true;
        }

        String optionName() {
            return null;
        }

        Component description() {
            return null;
        }

        Component footer() {
            return null;
        }

        abstract void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered);

        boolean click(double mouseX, int right, int button) {
            return false;
        }
    }

    static final class TitleRow extends Row {
        private final Component packTitle;
        private Component resultCountText;

        TitleRow(LumenOptionsScreen screen, Component packTitle) {
            super(screen);
            this.packTitle = packTitle;
        }

        void showResultCount(int resultCount) {
            this.resultCountText = Component.translatable(RESULT_COUNT_KEY, resultCount);
        }

        @Override
        int leftInset() {
            return HEADER_INSET;
        }

        @Override
        boolean isHoverable() {
            return false;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            this.screen.renderTitleHeader(graphics, x, y, width, this.packTitle, this.resultCountText);
        }
    }

    static final class SectionRow extends Row {
        private final LumenOptionPage page;
        private final String firstResultOptionName;
        private final Component text;

        private SectionRow(LumenOptionsScreen screen, LumenOptionPage page, String firstResultOptionName) {
            super(screen);
            this.page = page;
            this.firstResultOptionName = firstResultOptionName;
            this.text = sectionHeaderText(page.breadcrumb());
        }

        static SectionRow pageHeader(LumenOptionsScreen screen, LumenOptionPage page) {
            return new SectionRow(screen, page, null);
        }

        static SectionRow searchResultHeader(LumenOptionsScreen screen, LumenOptionPage page,
                String firstResultOptionName) {
            return new SectionRow(screen, page, firstResultOptionName);
        }

        @Override
        int leftInset() {
            return HEADER_INSET;
        }

        @Override
        boolean isHoverable() {
            return this.isSearchResultHeader();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            this.screen.renderSectionHeader(graphics, x, y, width, this.text, isHovered);
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!this.isSearchResultHeader() || !isPrimaryClick(button)) {
                return false;
            }
            this.screen.playClickSound();
            this.screen.revealOption(this.page, this.firstResultOptionName);
            return true;
        }

        private boolean isSearchResultHeader() {
            return this.firstResultOptionName != null;
        }
    }

    abstract static class EntryRow extends Row {
        private final Component label;
        private final Component editedLabel;

        EntryRow(LumenOptionsScreen screen, Component label) {
            super(screen);
            this.label = label;
            this.editedLabel = label.copy().withStyle(ChatFormatting.ITALIC);
        }

        @Override
        final void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            this.screen.renderRevealHighlight(graphics, this.optionName(), x, y, width);
            if (this.isNonDefault()) {
                renderRowMarker(graphics, x, y, ROW_HEIGHT);
            }
            int maxValueWidth = width / 2;
            int controlWidth = this.renderControl(graphics, x + width, y, maxValueWidth, isHovered);
            Component shownLabel = this.isModified() ? this.editedLabel : this.label;
            this.screen.renderLabel(graphics, x, y, width, shownLabel, color(TEXT), controlWidth);
        }

        boolean isModified() {
            return false;
        }

        boolean isNonDefault() {
            return false;
        }

        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            return NO_CONTROL_WIDTH;
        }
    }

    static class OptionRow extends EntryRow {
        final LumenOptionsState state;
        final LumenOptionSet.LumenOption option;
        final List<String> candidates;

        OptionRow(LumenOptionsScreen screen, LumenOptionsState state, LumenOptionSet.LumenOption option,
                List<String> candidates) {
            super(screen, state.optionName(option.name()));
            this.state = state;
            this.option = option;
            this.candidates = candidates;
        }

        static OptionRow create(LumenOptionsScreen screen, LumenOptionsState state, LumenOptionSet.LumenOption option) {
            List<String> candidates = state.candidates(option);
            if (!hasChoice(candidates)) {
                return new OptionRow(screen, state, option, candidates);
            }
            if (option.kind() == LumenOptionSet.Kind.TOGGLE) {
                return new ToggleRow(screen, state, option, candidates);
            }
            if (state.pack.properties().sliders().contains(option.name())) {
                return new SliderRow(screen, state, option, candidates);
            }
            return new CycleRow(screen, state, option, candidates);
        }

        @Override
        String optionName() {
            return this.option.name();
        }

        String currentValue() {
            return this.state.value(this.option.name());
        }

        Component currentValueName() {
            return this.state.valueName(this.option, this.currentValue());
        }

        @Override
        boolean isModified() {
            return this.state.isModified(this.option.name());
        }

        @Override
        boolean isNonDefault() {
            return this.state.isNonDefault(this.option);
        }

        @Override
        Component description() {
            return this.state.optionComment(this.option.name());
        }

        @Override
        Component footer() {
            if (!hasChoice(this.candidates)) {
                return null;
            }
            Component defaultValueName = this.state.valueName(this.option, this.option.defaultValue());
            return Component.translatable(DEFAULT_VALUE_KEY, defaultValueName);
        }

        void stepWrappingAround(int direction) {
            int index = this.candidates.indexOf(this.currentValue());
            int nextIndex = index < 0 ? 0 : Math.floorMod(index + direction, this.candidates.size());
            this.screen.setOptionValue(this.option.name(), this.candidates.get(nextIndex));
        }
    }

    static final class ToggleRow extends OptionRow {
        ToggleRow(LumenOptionsScreen screen, LumenOptionsState state, LumenOptionSet.LumenOption option,
                List<String> candidates) {
            super(screen, state, option, candidates);
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            renderTickBox(graphics, right, y, this.isOn(), true);
            return TICK_BOX_CONTROL_WIDTH;
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isPrimaryClick(button)) {
                return false;
            }
            this.screen.playClickSound();
            String toggledValue = this.isOn() ? LumenOptionsState.TOGGLE_OFF_VALUE : LumenOptionsState.TOGGLE_ON_VALUE;
            this.screen.setOptionValue(this.option.name(), toggledValue);
            return true;
        }

        private boolean isOn() {
            return LumenOptionsState.TOGGLE_ON_VALUE.equals(this.currentValue());
        }
    }

    static final class CycleRow extends OptionRow {
        CycleRow(LumenOptionsScreen screen, LumenOptionsState state, LumenOptionSet.LumenOption option,
                List<String> candidates) {
            super(screen, state, option, candidates);
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            return this.screen.renderValue(graphics, right, y, this.currentValueName(), maxValueWidth, color(TEXT));
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isCycleClick(button)) {
                return false;
            }
            this.screen.playClickSound();
            this.stepWrappingAround(cycleDirection(button));
            return true;
        }
    }

    static final class SliderRow extends OptionRow {
        SliderRow(LumenOptionsScreen screen, LumenOptionsState state, LumenOptionSet.LumenOption option,
                List<String> candidates) {
            super(screen, state, option, candidates);
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            return this.screen.renderSlider(graphics, right, y, this.currentValueName(), maxValueWidth,
                    this.currentPosition(), isHovered);
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isPrimaryClick(button) || !isOverSlider(mouseX, right)) {
                return false;
            }
            this.screen.startDragging(this);
            this.dragTo(mouseX, right);
            return true;
        }

        void dragTo(double mouseX, int right) {
            int index = (int) Math.round(sliderPosition(mouseX, right) * this.lastCandidateIndex());
            String value = this.candidates.get(index);
            if (!value.equals(this.currentValue())) {
                this.screen.setOptionValue(this.option.name(), value);
            }
        }

        private double currentPosition() {
            int index = Math.max(0, this.candidates.indexOf(this.currentValue()));
            return (double) index / this.lastCandidateIndex();
        }

        private int lastCandidateIndex() {
            return this.candidates.size() - 1;
        }
    }

    static final class ProfileRow extends EntryRow {
        private final LumenOptionsState state;
        private final List<String> profileNames;

        ProfileRow(LumenOptionsScreen screen, LumenOptionsState state) {
            super(screen, Component.translatable(PROFILE_LABEL_KEY));
            this.state = state;
            this.profileNames = new ArrayList<>(state.pack.properties().profiles().keySet());
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            Component profileName = this.state.profileName(this.state.profile());
            int valueWidth = this.screen.renderValue(graphics, right, y, profileName, maxValueWidth, color(TEXT));
            if (!isHovered) {
                return valueWidth;
            }
            return valueWidth + this.screen.renderValue(graphics, right - valueWidth, y, PROFILE_HINT,
                    maxValueWidth - valueWidth, color(MUTED));
        }

        @Override
        boolean isModified() {
            return this.state.isProfileModified();
        }

        @Override
        Component description() {
            return this.state.profileComment();
        }

        @Override
        Component footer() {
            return Component.translatable(PROFILE_TOOLTIP_KEY);
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isCycleClick(button)) {
                return false;
            }
            String nextProfile = this.neighbourProfile(cycleDirection(button));
            this.screen.playClickSound();
            this.screen.selectProfile(nextProfile);
            return true;
        }

        private String neighbourProfile(int direction) {
            int index = this.profileNames.indexOf(this.state.profile());
            if (index < 0) {
                return this.profileEnteredFromCustom(direction);
            }
            return this.profileNames.get(Math.floorMod(index + direction, this.profileNames.size()));
        }

        private String profileEnteredFromCustom(int direction) {
            int lastIndex = this.profileNames.size() - 1;
            return this.profileNames.get(direction == NEXT ? 0 : lastIndex);
        }
    }

    static final class LinkRow extends EntryRow {
        private final LumenOptionsState state;
        private final String screenKey;

        LinkRow(LumenOptionsScreen screen, LumenOptionsState state, String screenKey) {
            super(screen, state.screenName(screenKey));
            this.state = state;
            this.screenKey = screenKey;
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            return this.screen.renderValue(graphics, right, y, LINK_ARROW, maxValueWidth, color(TEXT));
        }

        @Override
        Component description() {
            return this.state.screenComment(this.screenKey);
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isPrimaryClick(button)) {
                return false;
            }
            this.screen.playClickSound();
            this.screen.openLinkedPage(this.screenKey);
            return true;
        }
    }
}
