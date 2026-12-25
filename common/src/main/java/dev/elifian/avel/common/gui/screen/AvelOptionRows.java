package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.PALETTE;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.color;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.NO_SLIDER_TRIM;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.ROW_HEIGHT;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.ROW_INSET;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.TICK_BOX_CONTROL_WIDTH;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.isOverSlider;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.renderRowBackground;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.renderRowMarker;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.renderTickBox;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.sliderPosition;

import com.google.common.primitives.Doubles;
import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.gui.option.AvelOptionsState;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.chaoslib.core.screen.ChaosRowKeys;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class AvelOptionRows {
    private static final String RESULT_COUNT_KEY = "avel.options.search.results";
    private static final String DEFAULT_VALUE_KEY = "avel.options.default";
    private static final String PROFILE_LABEL_KEY = "avel.options.profile";
    private static final String PROFILE_TOOLTIP_KEY = "avel.options.profile.tooltip";
    private static final Component LINK_LABEL = Component.translatable("avel.settings.open");
    private static final int HEADER_INSET = 0;
    private static final int NO_CONTROL_WIDTH = 0;
    private static final int NEXT = 1;
    private static final int PREVIOUS = -1;
    private static final Component PROFILE_HINT = Component.translatable("avel.options.profile.hint");

    private AvelOptionRows() {
    }

    private static boolean isPrimaryClick(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT;
    }

    private static boolean isCycleClick(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT;
    }

    private static int cycleDirection(int button) {
        boolean isBackward = button == InputConstants.MOUSE_BUTTON_RIGHT || ChaosRowKeys.isShift();
        return isBackward ? PREVIOUS : NEXT;
    }

    private static boolean hasChoice(List<String> candidates) {
        return candidates.size() > 1;
    }

    abstract static class Row {
        final AvelOptionsScreen screen;
        int contentTop;

        Row(AvelOptionsScreen screen) {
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

        boolean isFocusable() {
            return false;
        }

        /** Enter, keypad Enter and Space. */
        boolean activate() {
            return false;
        }

        /** Left and Right: {@code direction} is -1 or 1, {@code count} the number of steps. */
        boolean step(int direction, int count) {
            return false;
        }

        boolean click(double mouseX, int right, int button) {
            return false;
        }
    }

    static final class TitleRow extends Row {
        private final Component packTitle;
        private Component resultCountText;

        TitleRow(AvelOptionsScreen screen, Component packTitle) {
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
        private final AvelOptionPage page;
        private final String firstResultOptionName;
        private final Component text;

        private SectionRow(AvelOptionsScreen screen, AvelOptionPage page, String firstResultOptionName) {
            super(screen);
            this.page = page;
            this.firstResultOptionName = firstResultOptionName;
            this.text = page.breadcrumb();
        }

        static SectionRow pageHeader(AvelOptionsScreen screen, AvelOptionPage page) {
            return new SectionRow(screen, page, null);
        }

        static SectionRow searchResultHeader(AvelOptionsScreen screen, AvelOptionPage page, String firstResultOptionName) {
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
            if (!this.isSearchResultHeader() || !isPrimaryClick(button)) return false;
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

        EntryRow(AvelOptionsScreen screen, Component label) {
            super(screen);
            this.label = label;
            this.editedLabel = label.copy().withStyle(ChatFormatting.ITALIC);
        }

        @Override
        final void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            this.screen.renderRevealHighlight(graphics, this.optionName(), x, y, width);
            if (this.isNonDefault()) renderRowMarker(graphics, PALETTE, x, y, ROW_HEIGHT);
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
        final AvelOptionsState state;
        final AvelOptionSet.AvelOption option;
        final List<String> candidates;

        OptionRow(AvelOptionsScreen screen, AvelOptionsState state, AvelOptionSet.AvelOption option, List<String> candidates) {
            super(screen, state.optionName(option.name()));
            this.state = state;
            this.option = option;
            this.candidates = candidates;
        }

        static OptionRow create(AvelOptionsScreen screen, AvelOptionsState state, AvelOptionSet.AvelOption option) {
            List<String> candidates = state.candidates(option);
            if (!hasChoice(candidates)) return new OptionRow(screen, state, option, candidates);
            if (option.kind() == AvelOptionSet.Kind.TOGGLE) return new ToggleRow(screen, state, option, candidates);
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
            if (!hasChoice(this.candidates)) return null;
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
        ToggleRow(AvelOptionsScreen screen, AvelOptionsState state, AvelOptionSet.AvelOption option, List<String> candidates) {
            super(screen, state, option, candidates);
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            renderTickBox(graphics, PALETTE, right, y, this.isOn(), true);
            return TICK_BOX_CONTROL_WIDTH;
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isPrimaryClick(button)) return false;
            this.screen.playClickSound();
            String toggledValue = this.isOn() ? AvelOptionsState.TOGGLE_OFF_VALUE : AvelOptionsState.TOGGLE_ON_VALUE;
            this.screen.setOptionValue(this.option.name(), toggledValue);
            return true;
        }

        @Override
        boolean isFocusable() {
            return true;
        }

        @Override
        boolean activate() {
            return this.click(0.0, 0, InputConstants.MOUSE_BUTTON_LEFT);
        }

        @Override
        boolean step(int direction, int count) {
            return this.activate();
        }

        private boolean isOn() {
            return AvelOptionsState.TOGGLE_ON_VALUE.equals(this.currentValue());
        }
    }

    static final class CycleRow extends OptionRow {
        CycleRow(AvelOptionsScreen screen, AvelOptionsState state, AvelOptionSet.AvelOption option, List<String> candidates) {
            super(screen, state, option, candidates);
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            return this.screen.renderValue(graphics, right, y, this.currentValueName(), maxValueWidth, color(TEXT));
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isCycleClick(button)) return false;
            this.screen.playClickSound();
            this.stepWrappingAround(cycleDirection(button));
            return true;
        }

        @Override
        boolean isFocusable() {
            return true;
        }

        @Override
        boolean activate() {
            this.screen.playClickSound();
            this.stepWrappingAround(NEXT);
            return true;
        }

        @Override
        boolean step(int direction, int count) {
            this.screen.playClickSound();
            this.stepWrappingAround(direction * count);
            return true;
        }
    }

    static final class SliderRow extends OptionRow {
        SliderRow(AvelOptionsScreen screen, AvelOptionsState state, AvelOptionSet.AvelOption option, List<String> candidates) {
            super(screen, state, option, candidates);
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            if (this.screen.entry.isOwnedBy(this)) {
                return this.screen.renderSliderEntry(graphics, right, NO_SLIDER_TRIM, y, this.currentPosition());
            }
            return this.screen.renderSlider(graphics, right, NO_SLIDER_TRIM, y, this.currentValueName(), maxValueWidth, this.currentPosition(), true, isHovered);
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isPrimaryClick(button) || !isOverSlider(mouseX, right, NO_SLIDER_TRIM)) return false;
            this.screen.startDragging(this);
            this.dragTo(mouseX, right);
            return true;
        }

        @Override
        boolean isFocusable() {
            return true;
        }

        @Override
        boolean activate() {
            this.screen.openEntry(this, this.currentValue());
            return true;
        }

        @Override
        boolean step(int direction, int count) {
            int index = Mth.clamp(this.currentIndex() + direction * count, 0, this.lastCandidateIndex());
            this.setCandidate(index);
            return true;
        }

        void applyTyped(String text) {
            Double typed = Doubles.tryParse(text.trim().replace(',', '.'));
            if (typed == null) return;
            int nearest = -1;
            double nearestDistance = Double.MAX_VALUE;
            for (int i = 0; i < this.candidates.size(); i++) {
                Double candidate = Doubles.tryParse(this.candidates.get(i));
                if (candidate == null) continue;
                double distance = Math.abs(candidate - typed);
                if (distance <= nearestDistance) {
                    nearest = i;
                    nearestDistance = distance;
                }
            }
            if (nearest >= 0) this.setCandidate(nearest);
        }

        void dragTo(double mouseX, int right) {
            this.setCandidate((int) Math.round(sliderPosition(mouseX, right, NO_SLIDER_TRIM) * this.lastCandidateIndex()));
        }

        private void setCandidate(int index) {
            String value = this.candidates.get(index);
            if (!value.equals(this.currentValue())) this.screen.setOptionValue(this.option.name(), value);
        }

        private int currentIndex() {
            return Math.max(0, this.candidates.indexOf(this.currentValue()));
        }

        private double currentPosition() {
            return (double) this.currentIndex() / this.lastCandidateIndex();
        }

        private int lastCandidateIndex() {
            return this.candidates.size() - 1;
        }
    }

    static final class ProfileRow extends EntryRow {
        private final AvelOptionsState state;
        private final List<String> profileNames;

        ProfileRow(AvelOptionsScreen screen, AvelOptionsState state) {
            super(screen, Component.translatable(PROFILE_LABEL_KEY));
            this.state = state;
            this.profileNames = new ArrayList<>(state.pack.properties().profiles().keySet());
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            Component profileName = this.state.profileName(this.state.profile());
            int valueWidth = this.screen.renderValue(graphics, right, y, profileName, maxValueWidth, color(TEXT));
            if (!isHovered) return valueWidth;
            int hintWidth = this.screen.renderValue(graphics, right - valueWidth, y, PROFILE_HINT, maxValueWidth - valueWidth, color(MUTED));
            return valueWidth + hintWidth;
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
            if (!isCycleClick(button)) return false;
            String nextProfile = this.neighbourProfile(cycleDirection(button));
            this.screen.playClickSound();
            this.screen.selectProfile(nextProfile);
            return true;
        }

        @Override
        boolean isFocusable() {
            return true;
        }

        @Override
        boolean activate() {
            return this.click(0.0, 0, InputConstants.MOUSE_BUTTON_LEFT);
        }

        @Override
        boolean step(int direction, int count) {
            this.screen.playClickSound();
            this.screen.selectProfile(this.neighbourProfile(direction));
            return true;
        }

        private String neighbourProfile(int direction) {
            int index = this.profileNames.indexOf(this.state.profile());
            if (index < 0) return this.profileEnteredFromCustom(direction);
            return this.profileNames.get(Math.floorMod(index + direction, this.profileNames.size()));
        }

        private String profileEnteredFromCustom(int direction) {
            int lastIndex = this.profileNames.size() - 1;
            return this.profileNames.get(direction == NEXT ? 0 : lastIndex);
        }
    }

    static final class LinkRow extends EntryRow {
        private final AvelOptionsState state;
        private final String screenKey;

        LinkRow(AvelOptionsScreen screen, AvelOptionsState state, String screenKey) {
            super(screen, state.screenName(screenKey));
            this.state = state;
            this.screenKey = screenKey;
        }

        @Override
        int renderControl(GuiGraphics graphics, int right, int y, int maxValueWidth, boolean isHovered) {
            return this.screen.renderLink(graphics, right, y, LINK_LABEL, maxValueWidth, true);
        }

        @Override
        Component description() {
            return this.state.screenComment(this.screenKey);
        }

        @Override
        boolean click(double mouseX, int right, int button) {
            if (!isPrimaryClick(button)) return false;
            this.screen.playClickSound();
            this.screen.openLinkedPage(this.screenKey);
            return true;
        }

        @Override
        boolean isFocusable() {
            return true;
        }

        @Override
        boolean activate() {
            return this.click(0.0, 0, InputConstants.MOUSE_BUTTON_LEFT);
        }
    }
}
