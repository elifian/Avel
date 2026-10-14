package dev.elifian.chaoslumen.common.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.gui.widget.LumenFlatButton;
import dev.elifian.chaoslumen.common.runtime.LumenExampleSwitch;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.LumenOverridePolicy;
import dev.elifian.chaoslumen.common.runtime.control.LumenOverrideTarget;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

public final class LumenModOverridesScreen extends LumenStyledScreen {
    private static final int LIST_TOP = MARGIN;
    private static final int HEADER_INSET = 0;
    private static final int NOTE_TEXT_TOP = 5;
    private static final float MILLIS_PER_SECOND = 1000.0f;
    private static final String SECONDS_FORMAT = "%.1f";
    private static final String WEIGHT_FORMAT = "%.2f";
    private static final Component DETAIL_SEPARATOR = Component.literal(" \u00B7 ");
    private static final Component EXPANDED_MARKER = Component.literal("\u25BE ");
    private static final Component COLLAPSED_MARKER = Component.literal("\u25B8 ");
    private static final int TARGET_ROW_INDENT = 12;

    private final Component heading;
    private final Set<String> blockedOwners = new TreeSet<>();
    private final Map<String, Set<LumenOverrideTarget>> blockedTargetsByOwner = new TreeMap<>();
    private final Set<String> expandedOwners = new HashSet<>();
    private final List<Row> rows = new ArrayList<>();
    private boolean areModOverridesEnabled;
    private Component summary;
    private int rowsWidth;
    private int rowsBottom;
    private int contentHeight;
    private double scroll;

    public LumenModOverridesScreen(Screen parent) {
        super(Component.translatable("chaoslumen.overrides.title"), parent);
        this.heading = titleHeaderText(this.title);
        LumenOverridePolicy policy = LumenRuntimeManager.get().overridePolicy();
        this.areModOverridesEnabled = policy.areModOverridesEnabled();
        this.blockedOwners.addAll(policy.blockedOwners());
        policy.blockedTargetsByOwner().forEach((owner, targets) -> this.blockedTargetsByOwner.put(owner,
                new TreeSet<>(targets)));
    }

    @Override
    protected void init() {
        this.rowsBottom = this.listBottom();
        this.rowsWidth = this.width - 2 * MARGIN - SCROLLBAR_SPACE;
        this.addRenderableWidget(new LumenFlatButton(this.width - MARGIN - BUTTON_WIDTH, this.buttonTop(),
                BUTTON_WIDTH, BUTTON_HEIGHT, CommonComponents.GUI_DONE, this::onClose));
        this.rebuildRows();
    }

    @Override
    public void tick() {
        this.rebuildRows();
    }

    private void rebuildRows() {
        List<LumenOverrideInfo> overrides = LumenRuntimeManager.get().activeOverrides();
        this.rows.clear();
        int y = this.addRow(new TitleRow(), 0);
        y = this.addRow(new MasterSwitchRow(), y + GROUP_GAP);
        y = this.addOwnerSection(y);
        y = this.addOverrideSection(overrides, y);
        y = this.addExampleSection(y);
        this.contentHeight = y;
        this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
        this.summary = this.areModOverridesEnabled
                ? Component.translatable("chaoslumen.overrides.summary", overrides.size(), this.blockedOwners.size(),
                        this.blockedTargetCount())
                : Component.translatable("chaoslumen.overrides.disabled");
    }

    private int blockedTargetCount() {
        int count = 0;
        for (Set<LumenOverrideTarget> targets : this.blockedTargetsByOwner.values()) {
            count += targets.size();
        }
        return count;
    }

    private int addOwnerSection(int y) {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        Set<String> knownOrBlockedOwners = manager.knownOwners();
        knownOrBlockedOwners.addAll(this.blockedOwners);
        knownOrBlockedOwners.addAll(this.blockedTargetsByOwner.keySet());
        if (knownOrBlockedOwners.isEmpty()) {
            return y;
        }
        int rowY = this.addSectionHeader(Component.translatable("chaoslumen.overrides.mods"), y);
        for (String owner : knownOrBlockedOwners) {
            Set<LumenOverrideTarget> targets = manager.knownTargets(owner);
            targets.addAll(this.blockedTargetsOf(owner));
            rowY = this.addRow(new OwnerRow(owner, targets.size()), rowY);
            if (this.expandedOwners.contains(owner)) {
                rowY = this.addTargetRows(owner, targets, rowY);
            }
        }
        return rowY;
    }

    private int addTargetRows(String owner, Set<LumenOverrideTarget> targets, int y) {
        int rowY = y;
        for (LumenOverrideTarget target : targets) {
            rowY = this.addRow(new TargetRow(owner, target), rowY);
        }
        return rowY;
    }

    private int addOverrideSection(List<LumenOverrideInfo> overrides, int y) {
        int rowY = this.addSectionHeader(Component.translatable("chaoslumen.overrides.active"), y);
        if (overrides.isEmpty()) {
            rowY = this.addRow(new NoteRow(Component.translatable("chaoslumen.overrides.none")), rowY);
        }
        for (LumenOverrideInfo info : overrides) {
            rowY = this.addRow(new OverrideRow(info), rowY);
        }
        return rowY;
    }

    private int addExampleSection(int y) {
        int rowY = this.addSectionHeader(Component.translatable("chaoslumen.overrides.examples"), y);
        for (LumenExample example : LumenRuntimeManager.get().examples().examples()) {
            rowY = this.addRow(new ExampleRow(example), rowY);
        }
        return rowY;
    }

    private int addSectionHeader(Component title, int y) {
        return this.addRow(new SectionRow(title), y + SECTION_GAP) + GROUP_GAP;
    }

    private int addRow(Row row, int contentY) {
        row.contentTop = contentY;
        this.rows.add(row);
        return contentY + row.height();
    }

    private void applyOverridePolicy() {
        LumenRuntimeManager.get().applyOverridePolicy(new LumenOverridePolicy(this.areModOverridesEnabled,
                this.blockedOwners, this.blockedTargetsByOwner));
        this.rebuildRows();
    }

    @Override
    LumenMenuScreen menuScreen() {
        return LumenMenuScreen.OVERRIDES;
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int right = this.rowsRight();
        graphics.enableScissor(MARGIN, LIST_TOP, right, this.rowsBottom);
        for (Row row : this.rows) {
            this.renderRowIfVisible(graphics, row, mouseX, mouseY);
        }
        graphics.disableScissor();
        renderScrollbar(graphics, right + MARGIN, LIST_TOP, this.rowsBottom, this.scroll, this.contentHeight);
    }

    private void renderRowIfVisible(GuiGraphics graphics, Row row, int mouseX, int mouseY) {
        int y = LIST_TOP + row.contentTop - (int) this.scroll;
        int bottom = y + row.height();
        if (bottom <= LIST_TOP || y >= this.rowsBottom) {
            return;
        }
        int x = MARGIN + row.inset();
        int right = this.rowsRight();
        boolean isHovered = row.isClickable() && mouseX >= x && mouseX < right
                && mouseY >= Math.max(y, LIST_TOP) && mouseY < Math.min(bottom, this.rowsBottom);
        row.render(graphics, x, y, right - x, isHovered);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        boolean isOverRows = mouseY >= LIST_TOP && mouseY < this.rowsBottom && mouseX < this.rowsRight();
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isOverRows) {
            return false;
        }
        double contentY = mouseY - LIST_TOP + this.scroll;
        for (Row row : this.rows) {
            if (row.isClickable() && mouseX >= MARGIN + row.inset() && row.containsContentY(contentY)) {
                this.playClickSound();
                row.onClick(mouseX);
                return true;
            }
        }
        return false;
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

    private int rowsRight() {
        return MARGIN + this.rowsWidth;
    }

    private double maxScroll() {
        return Math.max(0, this.contentHeight - (this.rowsBottom - LIST_TOP));
    }

    private boolean isOwnerBlocked(String owner) {
        return !this.areModOverridesEnabled || this.blockedOwners.contains(owner);
    }

    private Set<LumenOverrideTarget> blockedTargetsOf(String owner) {
        return this.blockedTargetsByOwner.getOrDefault(owner, Set.of());
    }

    private boolean isBlocked(String owner, LumenOverrideTarget target) {
        return this.isOwnerBlocked(owner) || this.blockedTargetsOf(owner).contains(target);
    }

    private static void toggle(Set<String> set, String element) {
        if (!set.remove(element)) {
            set.add(element);
        }
    }

    private static Component targetLabel(LumenOverrideTarget target) {
        String kindName = target.kind().name().toLowerCase(Locale.ROOT);
        Component kind = Component.translatable("chaoslumen.overrides.kind." + kindName);
        return Component.translatable("chaoslumen.overrides.entry", kind, targetName(target, kindName));
    }

    private static Component targetName(LumenOverrideTarget target, String kindName) {
        boolean isBuiltInTarget = target.kind() == LumenOverrideInfo.Kind.SCENE
                || target.kind() == LumenOverrideInfo.Kind.ELEMENT;
        if (!isBuiltInTarget) {
            return Component.literal(target.name());
        }
        String nameKey = "chaoslumen.overrides." + kindName + "." + target.name().toLowerCase(Locale.ROOT);
        return Component.translatableWithFallback(nameKey, target.name());
    }

    private abstract static class Row {
        int contentTop;

        int inset() {
            return ROW_INSET;
        }

        int height() {
            return ROW_HEIGHT;
        }

        boolean isClickable() {
            return false;
        }

        boolean containsContentY(double contentY) {
            return contentY >= this.contentTop && contentY < this.contentTop + this.height();
        }

        void onClick(double mouseX) {
        }

        abstract void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered);
    }

    private final class TitleRow extends Row {
        @Override
        int inset() {
            return HEADER_INSET;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            screen.renderTitleHeader(graphics, x, y, width, screen.heading, screen.summary);
        }
    }

    private final class SectionRow extends Row {
        private final Component title;

        SectionRow(Component title) {
            this.title = sectionHeaderText(title);
        }

        @Override
        int inset() {
            return HEADER_INSET;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen.this.renderSectionHeader(graphics, x, y, width, this.title, false);
        }
    }

    private final class MasterSwitchRow extends Row {
        private final Component label = Component.translatable("chaoslumen.overrides.enabled");

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            screen.areModOverridesEnabled = !screen.areModOverridesEnabled;
            screen.applyOverridePolicy();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            renderTickBox(graphics, x + width, y, screen.areModOverridesEnabled, true);
            screen.renderLabel(graphics, x, y, width, this.label, color(TEXT), TICK_BOX_CONTROL_WIDTH);
        }
    }

    private final class ExampleRow extends Row {
        private static final int DESCRIPTION_RAISE = 4;

        private final LumenExample example;
        private final Component label;
        private final Component description;

        ExampleRow(LumenExample example) {
            this.example = example;
            this.label = Component.translatable("chaoslumen.example." + example.id());
            this.description = Component.translatable("chaoslumen.example." + example.id() + ".description");
        }

        @Override
        int height() {
            return ROW_HEIGHT + DETAIL_LINE_HEIGHT;
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX) {
            LumenExampleSwitch examples = LumenRuntimeManager.get().examples();
            examples.setEnabled(this.example, !examples.isEnabled(this.example));
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            boolean isEnabled = LumenRuntimeManager.get().examples().isEnabled(this.example);
            renderRowBackground(graphics, x, y, width, this.height(), isHovered);
            renderTickBox(graphics, x + width, y, isEnabled, true);
            screen.renderLabel(graphics, x, y, width, this.label, color(TEXT), TICK_BOX_CONTROL_WIDTH);
            screen.renderDetailLine(graphics, x, y + ROW_HEIGHT - DESCRIPTION_RAISE, width, this.description);
        }
    }

    private final class NoteRow extends Row {
        private final Component text;

        NoteRow(Component text) {
            this.text = text;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            graphics.drawCenteredString(LumenModOverridesScreen.this.font, this.text, x + width / 2,
                    y + NOTE_TEXT_TOP, color(MUTED));
        }
    }

    private final class OwnerRow extends Row {
        private final String owner;
        private final boolean isExpandable;
        private final Component label;
        private final Component state;
        private final boolean isAllowed;

        OwnerRow(String owner, int targetCount) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            this.owner = owner;
            this.isExpandable = targetCount > 0;
            this.isAllowed = !screen.blockedOwners.contains(owner);
            this.state = this.isAllowed ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            this.label = this.isExpandable ? expandableLabel(screen.expandedOwners.contains(owner), owner, targetCount)
                    : Component.literal(owner);
        }

        private static Component expandableLabel(boolean isExpanded, String owner, int targetCount) {
            return Component.empty()
                    .append(isExpanded ? EXPANDED_MARKER : COLLAPSED_MARKER)
                    .append(Component.translatable("chaoslumen.overrides.mod_targets", owner, targetCount));
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            if (this.isExpandable && mouseX < this.blockToggleLeft()) {
                toggle(screen.expandedOwners, this.owner);
                screen.rebuildRows();
                return;
            }
            toggle(screen.blockedOwners, this.owner);
            screen.applyOverridePolicy();
        }

        private int blockToggleLeft() {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            return screen.rowsRight() - TICK_BOX_CONTROL_WIDTH - screen.font.width(this.state);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            if (!this.isAllowed) {
                renderRowMarker(graphics, x, y, ROW_HEIGHT);
            }
            int right = x + width;
            int tickBoxLeft = renderTickBox(graphics, right, y, this.isAllowed, screen.areModOverridesEnabled);
            int stateWidth = screen.renderValue(graphics, tickBoxLeft, y, this.state, width / 2,
                    this.isAllowed ? color(MUTED) : color(ERROR));
            int controlWidth = right - tickBoxLeft + stateWidth;
            int labelColor = screen.areModOverridesEnabled ? color(TEXT) : color(MUTED);
            screen.renderLabel(graphics, x, y, width, this.label, labelColor, controlWidth);
        }
    }

    private final class TargetRow extends Row {
        private final String owner;
        private final LumenOverrideTarget target;
        private final Component label;

        TargetRow(String owner, LumenOverrideTarget target) {
            this.owner = owner;
            this.target = target;
            this.label = targetLabel(target);
        }

        @Override
        int inset() {
            return ROW_INSET + TARGET_ROW_INDENT;
        }

        @Override
        boolean isClickable() {
            return !LumenModOverridesScreen.this.isOwnerBlocked(this.owner);
        }

        @Override
        void onClick(double mouseX) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            Set<LumenOverrideTarget> blockedTargets = screen.blockedTargetsByOwner.computeIfAbsent(this.owner,
                    key -> new TreeSet<>());
            if (!blockedTargets.remove(this.target)) {
                blockedTargets.add(this.target);
            }
            if (blockedTargets.isEmpty()) {
                screen.blockedTargetsByOwner.remove(this.owner);
            }
            screen.applyOverridePolicy();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            boolean isEditable = this.isClickable();
            boolean isAllowed = !screen.blockedTargetsOf(this.owner).contains(this.target);
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            if (!isAllowed) {
                renderRowMarker(graphics, x, y, ROW_HEIGHT);
            }
            int right = x + width;
            int tickBoxLeft = renderTickBox(graphics, right, y, isAllowed, isEditable);
            Component state = isAllowed ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            int stateWidth = screen.renderValue(graphics, tickBoxLeft, y, state, width / 2,
                    isAllowed ? color(MUTED) : color(ERROR));
            int controlWidth = right - tickBoxLeft + stateWidth;
            screen.renderLabel(graphics, x, y, width, this.label, isEditable ? color(TEXT) : color(MUTED),
                    controlWidth);
        }
    }

    private final class OverrideRow extends Row {
        private final Component label;
        private final Component value;
        private final Component details;
        private final int color;

        OverrideRow(LumenOverrideInfo info) {
            this.label = targetLabel(LumenOverrideTarget.of(info));
            this.value = info.value();
            this.color = info.isEffective() ? color(TEXT) : color(MUTED);
            this.details = this.describe(info);
        }

        private Component describe(LumenOverrideInfo info) {
            String weight = String.format(Locale.ROOT, WEIGHT_FORMAT, info.weight());
            MutableComponent details = Component.literal(info.owner())
                    .append(DETAIL_SEPARATOR)
                    .append(Component.translatable("chaoslumen.overrides.priority", info.priority()))
                    .append(DETAIL_SEPARATOR)
                    .append(Component.translatable("chaoslumen.overrides.weight", weight))
                    .append(DETAIL_SEPARATOR)
                    .append(timeLeft(info));
            if (!info.isEffective()) {
                boolean isBlocked = LumenModOverridesScreen.this.isBlocked(info.owner(), LumenOverrideTarget.of(info));
                details.append(DETAIL_SEPARATOR).append(Component.translatable(isBlocked
                        ? "chaoslumen.overrides.state.blocked" : "chaoslumen.overrides.state.overruled"));
            }
            return details;
        }

        private static Component timeLeft(LumenOverrideInfo info) {
            boolean isPermanent = info.remainingMillis() < 0L;
            if (isPermanent) {
                return Component.translatable("chaoslumen.overrides.permanent");
            }
            String seconds = String.format(Locale.ROOT, SECONDS_FORMAT, info.remainingMillis() / MILLIS_PER_SECOND);
            return Component.translatable("chaoslumen.overrides.time_left", seconds);
        }

        @Override
        int height() {
            return DETAIL_LINE_HEIGHT + ROW_HEIGHT;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            renderRowBackground(graphics, x, y, width, this.height(), false);
            screen.renderDetailLine(graphics, x, y, width, this.details);
            int mainLineY = y + DETAIL_LINE_HEIGHT;
            int valueWidth = screen.renderValue(graphics, x + width, mainLineY, this.value, width / 2, this.color);
            screen.renderLabel(graphics, x, mainLineY, width, this.label, this.color, valueWidth);
        }
    }
}
