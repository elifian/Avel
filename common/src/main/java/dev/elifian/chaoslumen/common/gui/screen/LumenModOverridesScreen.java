package dev.elifian.chaoslumen.common.gui.screen;

import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.ERROR;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.MUTED;
import static dev.elifian.chaoslumen.common.api.menu.LumenMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuScreen;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.gui.LumenModNames;
import dev.elifian.chaoslumen.common.gui.widget.LumenFlatButton;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverridePolicy;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenOverrideTarget;
import dev.elifian.chaoslumen.common.runtime.pack.LumenExampleSwitch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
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
    private static final String EXAMPLE_OWNER_PREFIX = ChaosLumen.MOD_ID + ":example_";
    private static final String EXAMPLE_SECTION = "example_api";
    private static final char OWNER_NAMESPACE_SEPARATOR = ':';
    private static final LumenModNames MOD_NAMES = ServiceLoader.load(LumenModNames.class)
            .findFirst()
            .orElseGet(LumenModNames.Ids::new);

    private final Component heading;
    private final Set<String> blockedOwners = new TreeSet<>();
    private final Map<String, Set<LumenOverrideTarget>> blockedTargetsByOwner = new TreeMap<>();
    private final Set<String> expandedOwners = new HashSet<>();
    private final Set<String> collapsedSections;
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
        this.collapsedSections = new TreeSet<>(LumenRuntimeManager.get()
                .setting(LumenConfig.COLLAPSED_OVERRIDE_SECTIONS));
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
        Set<String> owners = this.knownOrBlockedOwners();
        y = this.addModSections(owners, overrides, y);
        y = this.addExampleSection(owners, overrides, y);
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

    private Set<String> knownOrBlockedOwners() {
        Set<String> owners = LumenRuntimeManager.get().knownOwners();
        owners.addAll(this.blockedOwners);
        owners.addAll(this.blockedTargetsByOwner.keySet());
        return owners;
    }

    private int addModSections(Set<String> owners, List<LumenOverrideInfo> overrides, int y) {
        Map<String, Set<String>> ownersByMod = new TreeMap<>();
        for (String owner : owners) {
            if (!owner.startsWith(EXAMPLE_OWNER_PREFIX)) {
                ownersByMod.computeIfAbsent(modId(owner), key -> new TreeSet<>()).add(owner);
            }
        }
        if (ownersByMod.isEmpty()) {
            Component title = Component.translatable("chaoslumen.overrides.mods");
            int rowY = this.addRow(new SectionRow(title), y + SECTION_GAP);
            return this.addRow(new NoteRow(Component.translatable("chaoslumen.overrides.no_mods")), rowY + GROUP_GAP);
        }
        int rowY = y;
        for (Map.Entry<String, Set<String>> mod : ownersByMod.entrySet()) {
            Component modName = Component.literal(MOD_NAMES.modName(mod.getKey()));
            rowY = this.addRow(new CollapsibleSectionRow(mod.getKey(), modName), rowY + SECTION_GAP) + GROUP_GAP;
            if (this.collapsedSections.contains(mod.getKey())) {
                continue;
            }
            for (String owner : mod.getValue()) {
                rowY = this.addOwnerRows(owner, 0, rowY);
            }
            rowY = this.addOverrideRows(overrides, mod.getValue(), 0, rowY);
        }
        return rowY;
    }

    private int addExampleSection(Set<String> owners, List<LumenOverrideInfo> overrides, int y) {
        Component title = Component.translatable("chaoslumen.overrides.examples");
        int rowY = this.addRow(new CollapsibleSectionRow(EXAMPLE_SECTION, title), y + SECTION_GAP) + GROUP_GAP;
        if (this.collapsedSections.contains(EXAMPLE_SECTION)) {
            return rowY;
        }
        LumenExampleSwitch examples = LumenRuntimeManager.get().examples();
        for (LumenExample example : examples.examples()) {
            rowY = this.addRow(new ExampleRow(example), rowY);
            String owner = EXAMPLE_OWNER_PREFIX + example.id();
            if (examples.isEnabled(example) && owners.contains(owner)) {
                rowY = this.addOwnerRows(owner, TARGET_ROW_INDENT, rowY);
                rowY = this.addOverrideRows(overrides, Set.of(owner), TARGET_ROW_INDENT, rowY);
            }
        }
        return rowY;
    }

    private int addOwnerRows(String owner, int indent, int y) {
        Set<LumenOverrideTarget> targets = LumenRuntimeManager.get().knownTargets(owner);
        targets.addAll(this.blockedTargetsOf(owner));
        int rowY = this.addRow(new OwnerRow(owner, targets.size()), indent, y);
        if (this.expandedOwners.contains(owner)) {
            for (LumenOverrideTarget target : targets) {
                rowY = this.addRow(new TargetRow(owner, target), indent + TARGET_ROW_INDENT, rowY);
            }
        }
        return rowY;
    }

    private int addOverrideRows(List<LumenOverrideInfo> overrides, Set<String> owners, int indent, int y) {
        int rowY = y;
        for (LumenOverrideInfo info : overrides) {
            if (owners.contains(info.owner())) {
                rowY = this.addRow(new OverrideRow(info), indent, rowY);
            }
        }
        return rowY;
    }

    private static String modId(String owner) {
        int separator = owner.indexOf(OWNER_NAMESPACE_SEPARATOR);
        return separator < 0 ? owner : owner.substring(0, separator);
    }

    private int addRow(Row row, int contentY) {
        return this.addRow(row, 0, contentY);
    }

    private int addRow(Row row, int indent, int contentY) {
        row.contentTop = contentY;
        row.indent = indent;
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
        int indent;

        int inset() {
            return ROW_INSET + this.indent;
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

    private final class CollapsibleSectionRow extends Row {
        private final String key;
        private final Component title;

        CollapsibleSectionRow(String key, Component title) {
            this.key = key;
            boolean isCollapsed = LumenModOverridesScreen.this.collapsedSections.contains(key);
            this.title = Component.empty().append(isCollapsed ? COLLAPSED_MARKER : EXPANDED_MARKER).append(title);
        }

        @Override
        int inset() {
            return HEADER_INSET;
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX) {
            LumenModOverridesScreen screen = LumenModOverridesScreen.this;
            toggle(screen.collapsedSections, this.key);
            LumenRuntimeManager.get().setSetting(LumenConfig.COLLAPSED_OVERRIDE_SECTIONS,
                    new TreeSet<>(screen.collapsedSections));
            screen.rebuildRows();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            LumenModOverridesScreen.this.renderSectionHeader(graphics, x, y, width, this.title, isHovered);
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
