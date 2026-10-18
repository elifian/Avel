package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ERROR;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.gui.AvelModNames;
import dev.elifian.avel.common.gui.widget.AvelFlatButton;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.override.AvelOverridePolicy;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideTarget;
import dev.elifian.avel.common.runtime.pack.AvelExampleSwitch;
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
//#if MC >= 26.3
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

public final class AvelModOverridesScreen extends AvelStyledScreen {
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
    private static final String EXAMPLE_OWNER_PREFIX = Avel.MOD_ID + ":example_";
    private static final String EXAMPLE_SECTION = "example_api";
    private static final char OWNER_NAMESPACE_SEPARATOR = ':';
    private static final AvelModNames MOD_NAMES = ServiceLoader.load(AvelModNames.class).findFirst().orElseGet(AvelModNames.Ids::new);

    private final Set<String> blockedOwners = new TreeSet<>();
    private final Map<String, Set<AvelOverrideTarget>> blockedTargetsByOwner = new TreeMap<>();
    private final Set<String> expandedOwners = new HashSet<>();
    private final Set<String> collapsedSections;
    private final List<Row> rows = new ArrayList<>();
    private boolean areModOverridesEnabled;
    private Component summary;
    private int rowsWidth;
    private int rowsBottom;
    private int contentHeight;
    private double scroll;

    public AvelModOverridesScreen(Screen parent) {
        super(Component.translatable("avel.overrides.title"), parent);
        AvelOverridePolicy policy = AvelRuntimeManager.get().overridePolicy();
        this.areModOverridesEnabled = policy.areModOverridesEnabled();
        this.blockedOwners.addAll(policy.blockedOwners());
        policy.blockedTargetsByOwner().forEach((owner, targets) -> this.blockedTargetsByOwner.put(owner, new TreeSet<>(targets)));
        this.collapsedSections = new TreeSet<>(AvelRuntimeManager.get().setting(AvelConfig.COLLAPSED_OVERRIDE_SECTIONS));
    }

    @Override
    protected void init() {
        this.rowsBottom = this.listBottom();
        this.rowsWidth = this.width - 2 * MARGIN - SCROLLBAR_SPACE;
        this.addRenderableWidget(new AvelFlatButton(this.width - MARGIN - BUTTON_WIDTH, this.buttonTop(), BUTTON_WIDTH, BUTTON_HEIGHT, CommonComponents.GUI_DONE, this::onClose));
        this.rebuildRows();
    }

    @Override
    public void tick() {
        this.rebuildRows();
    }

    private void rebuildRows() {
        List<AvelOverrideInfo> overrides = AvelRuntimeManager.get().activeOverrides();
        this.rows.clear();
        int y = this.addRow(new TitleRow(), 0);
        y = this.addRow(new MasterSwitchRow(), y + GROUP_GAP);
        Set<String> owners = this.knownOrBlockedOwners();
        y = this.addModSections(owners, overrides, y);
        y = this.addExampleSection(owners, overrides, y);
        this.contentHeight = y;
        this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
        this.summary = this.areModOverridesEnabled
                ? Component.translatable("avel.overrides.summary", overrides.size(), this.blockedOwners.size(),
                        this.blockedTargetCount())
                : Component.translatable("avel.overrides.disabled");
    }

    private int blockedTargetCount() {
        int count = 0;
        for (Set<AvelOverrideTarget> targets : this.blockedTargetsByOwner.values()) {
            count += targets.size();
        }
        return count;
    }

    private Set<String> knownOrBlockedOwners() {
        Set<String> owners = AvelRuntimeManager.get().knownOwners();
        owners.addAll(this.blockedOwners);
        owners.addAll(this.blockedTargetsByOwner.keySet());
        return owners;
    }

    private int addModSections(Set<String> owners, List<AvelOverrideInfo> overrides, int y) {
        Map<String, Set<String>> ownersByMod = new TreeMap<>();
        for (String owner : owners) {
            if (!owner.startsWith(EXAMPLE_OWNER_PREFIX)) {
                ownersByMod.computeIfAbsent(modId(owner), key -> new TreeSet<>()).add(owner);
            }
        }
        if (ownersByMod.isEmpty()) {
            Component title = Component.translatable("avel.overrides.mods");
            int rowY = this.addRow(new SectionRow(title), y + SECTION_GAP);
            return this.addRow(new NoteRow(Component.translatable("avel.overrides.no_mods")), rowY + GROUP_GAP);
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

    private int addExampleSection(Set<String> owners, List<AvelOverrideInfo> overrides, int y) {
        Component title = Component.translatable("avel.overrides.examples");
        int rowY = this.addRow(new CollapsibleSectionRow(EXAMPLE_SECTION, title), y + SECTION_GAP) + GROUP_GAP;
        if (this.collapsedSections.contains(EXAMPLE_SECTION)) {
            return rowY;
        }
        AvelExampleSwitch examples = AvelRuntimeManager.get().examples();
        for (AvelExample example : examples.examples()) {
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
        Set<AvelOverrideTarget> targets = AvelRuntimeManager.get().knownTargets(owner);
        targets.addAll(this.blockedTargetsOf(owner));
        int rowY = this.addRow(new OwnerRow(owner, targets.size()), indent, y);
        if (this.expandedOwners.contains(owner)) {
            for (AvelOverrideTarget target : targets) {
                rowY = this.addRow(new TargetRow(owner, target), indent + TARGET_ROW_INDENT, rowY);
            }
        }
        return rowY;
    }

    private int addOverrideRows(List<AvelOverrideInfo> overrides, Set<String> owners, int indent, int y) {
        int rowY = y;
        for (AvelOverrideInfo info : overrides) {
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
        AvelRuntimeManager.get().applyOverridePolicy(new AvelOverridePolicy(this.areModOverridesEnabled, this.blockedOwners, this.blockedTargetsByOwner));
        this.rebuildRows();
    }

    @Override
    AvelMenuScreen menuScreen() {
        return AvelMenuScreen.OVERRIDES;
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
        if (bottom <= LIST_TOP || y >= this.rowsBottom) return;
        int x = MARGIN + row.inset();
        int right = this.rowsRight();
        boolean isWithinRowY = mouseY >= Math.max(y, LIST_TOP) && mouseY < Math.min(bottom, this.rowsBottom);
        boolean isHovered = row.isClickable() && mouseX >= x && mouseX < right && isWithinRowY;
        row.render(graphics, x, y, right - x, isHovered);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ int button = event.button();
        //$$ if (super.mouseClicked(mouseX, mouseY, button)) {
//#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
//#endif
            return true;
        }
        boolean isLeftClick = button == InputConstants.MOUSE_BUTTON_LEFT;
        if (isLeftClick && isOverScrollbar(mouseX, mouseY, this.rowsRight() + MARGIN, LIST_TOP, this.rowsBottom)) return this.startScrollbarDrag(mouseY,
                y -> this.scroll = scrollAt(y, LIST_TOP, this.rowsBottom, this.contentHeight));
        boolean isOverRows = mouseY >= LIST_TOP && mouseY < this.rowsBottom && mouseX < this.rowsRight();
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isOverRows) return false;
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

    private Set<AvelOverrideTarget> blockedTargetsOf(String owner) {
        return this.blockedTargetsByOwner.getOrDefault(owner, Set.of());
    }

    private boolean isBlocked(String owner, AvelOverrideTarget target) {
        return this.isOwnerBlocked(owner) || this.blockedTargetsOf(owner).contains(target);
    }

    private static void toggle(Set<String> set, String element) {
        if (!set.remove(element)) {
            set.add(element);
        }
    }

    private static Component targetLabel(AvelOverrideTarget target) {
        String kindName = target.kind().name().toLowerCase(Locale.ROOT);
        Component kind = Component.translatable("avel.overrides.kind." + kindName);
        return Component.translatable("avel.overrides.entry", kind, targetName(target, kindName));
    }

    private static Component targetName(AvelOverrideTarget target, String kindName) {
        boolean isBuiltInTarget = target.kind() == AvelOverrideInfo.Kind.SCENE || target.kind() == AvelOverrideInfo.Kind.ELEMENT;
        if (!isBuiltInTarget) {
            return Component.literal(target.name());
        }
        String nameKey = "avel.overrides." + kindName + "." + target.name().toLowerCase(Locale.ROOT);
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
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            screen.renderTitleHeader(graphics, x, y, width, screen.title, screen.summary);
        }
    }

    private final class SectionRow extends Row {
        private final Component title;

        SectionRow(Component title) {
            this.title = title;
        }

        @Override
        int inset() {
            return HEADER_INSET;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelModOverridesScreen.this.renderSectionHeader(graphics, x, y, width, this.title, false);
        }
    }

    private final class CollapsibleSectionRow extends Row {
        private final String key;
        private final Component title;

        CollapsibleSectionRow(String key, Component title) {
            this.key = key;
            boolean isCollapsed = AvelModOverridesScreen.this.collapsedSections.contains(key);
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
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            toggle(screen.collapsedSections, this.key);
            AvelRuntimeManager.get().setSetting(AvelConfig.COLLAPSED_OVERRIDE_SECTIONS, new TreeSet<>(screen.collapsedSections));
            screen.rebuildRows();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelModOverridesScreen.this.renderSectionHeader(graphics, x, y, width, this.title, isHovered);
        }
    }

    private final class MasterSwitchRow extends Row {
        private final Component label = Component.translatable("avel.overrides.enabled");

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            screen.areModOverridesEnabled = !screen.areModOverridesEnabled;
            screen.applyOverridePolicy();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            renderTickBox(graphics, x + width, y, screen.areModOverridesEnabled, true);
            screen.renderLabel(graphics, x, y, width, this.label, color(TEXT), TICK_BOX_CONTROL_WIDTH);
        }
    }

    private final class ExampleRow extends Row {
        private static final int DESCRIPTION_RAISE = 4;

        private final AvelExample example;
        private final Component label;
        private final Component description;

        ExampleRow(AvelExample example) {
            this.example = example;
            this.label = Component.translatable("avel.example." + example.id());
            this.description = Component.translatable("avel.example." + example.id() + ".description");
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
            AvelExampleSwitch examples = AvelRuntimeManager.get().examples();
            examples.setEnabled(this.example, !examples.isEnabled(this.example));
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            boolean isEnabled = AvelRuntimeManager.get().examples().isEnabled(this.example);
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
            graphics.drawCenteredString(AvelModOverridesScreen.this.font, this.text, x + width / 2, y + NOTE_TEXT_TOP, color(MUTED));
        }
    }

    private final class OwnerRow extends Row {
        private final String owner;
        private final boolean isExpandable;
        private final Component label;
        private final Component state;
        private final boolean isAllowed;

        OwnerRow(String owner, int targetCount) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            this.owner = owner;
            this.isExpandable = targetCount > 0;
            this.isAllowed = !screen.blockedOwners.contains(owner);
            this.state = this.isAllowed ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            this.label = this.isExpandable ? expandableLabel(screen.expandedOwners.contains(owner), owner, targetCount) : Component.literal(owner);
        }

        private static Component expandableLabel(boolean isExpanded, String owner, int targetCount) {
            return Component.empty()
                    .append(isExpanded ? EXPANDED_MARKER : COLLAPSED_MARKER)
                    .append(Component.translatable("avel.overrides.mod_targets", owner, targetCount));
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            if (this.isExpandable && mouseX < this.blockToggleLeft()) {
                toggle(screen.expandedOwners, this.owner);
                screen.rebuildRows();
                return;
            }
            toggle(screen.blockedOwners, this.owner);
            screen.applyOverridePolicy();
        }

        private int blockToggleLeft() {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            return screen.rowsRight() - TICK_BOX_CONTROL_WIDTH - screen.font.width(this.state);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            if (!this.isAllowed) renderRowMarker(graphics, x, y, ROW_HEIGHT);
            int right = x + width;
            int tickBoxLeft = renderTickBox(graphics, right, y, this.isAllowed, screen.areModOverridesEnabled);
            int valueColor = this.isAllowed ? color(MUTED) : color(ERROR);
            int stateWidth = screen.renderValue(graphics, tickBoxLeft, y, this.state, width / 2, valueColor);
            int controlWidth = right - tickBoxLeft + stateWidth;
            Component shownLabel = screen.areModOverridesEnabled ? this.label : disabledText(this.label);
            int labelColor = screen.areModOverridesEnabled ? color(TEXT) : color(MUTED);
            screen.renderLabel(graphics, x, y, width, shownLabel, labelColor, controlWidth);
        }
    }

    private final class TargetRow extends Row {
        private final String owner;
        private final AvelOverrideTarget target;
        private final Component label;

        TargetRow(String owner, AvelOverrideTarget target) {
            this.owner = owner;
            this.target = target;
            this.label = targetLabel(target);
        }

        @Override
        boolean isClickable() {
            return !AvelModOverridesScreen.this.isOwnerBlocked(this.owner);
        }

        @Override
        void onClick(double mouseX) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            Set<AvelOverrideTarget> blockedTargets = screen.blockedTargetsByOwner.computeIfAbsent(this.owner, key -> new TreeSet<>());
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
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            boolean isEditable = this.isClickable();
            boolean isAllowed = !screen.blockedTargetsOf(this.owner).contains(this.target);
            renderRowBackground(graphics, x, y, width, ROW_HEIGHT, isHovered);
            if (!isAllowed) renderRowMarker(graphics, x, y, ROW_HEIGHT);
            int right = x + width;
            int tickBoxLeft = renderTickBox(graphics, right, y, isAllowed, isEditable);
            Component state = isAllowed ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            int stateWidth = screen.renderValue(graphics, tickBoxLeft, y, state, width / 2, isAllowed ? color(MUTED) : color(ERROR));
            int controlWidth = right - tickBoxLeft + stateWidth;
            Component shownLabel = isEditable ? this.label : disabledText(this.label);
            screen.renderLabel(graphics, x, y, width, shownLabel, isEditable ? color(TEXT) : color(MUTED), controlWidth);
        }
    }

    private final class OverrideRow extends Row {
        private final Component label;
        private final Component value;
        private final Component details;
        private final int color;

        OverrideRow(AvelOverrideInfo info) {
            Component label = targetLabel(AvelOverrideTarget.of(info));
            this.label = info.isEffective() ? label : disabledText(label);
            this.value = info.isEffective() ? info.value() : disabledText(info.value());
            this.color = info.isEffective() ? color(TEXT) : color(MUTED);
            this.details = this.describe(info);
        }

        private Component describe(AvelOverrideInfo info) {
            String weight = String.format(Locale.ROOT, WEIGHT_FORMAT, info.weight());
            MutableComponent details = Component.literal(info.owner())
                    .append(DETAIL_SEPARATOR)
                    .append(Component.translatable("avel.overrides.priority", info.priority()))
                    .append(DETAIL_SEPARATOR)
                    .append(Component.translatable("avel.overrides.weight", weight))
                    .append(DETAIL_SEPARATOR)
                    .append(timeLeft(info));
            if (!info.isEffective()) {
                boolean isBlocked = AvelModOverridesScreen.this.isBlocked(info.owner(), AvelOverrideTarget.of(info));
                details.append(DETAIL_SEPARATOR).append(Component.translatable(isBlocked ? "avel.overrides.state.blocked" : "avel.overrides.state.overruled"));
            }
            return details;
        }

        private static Component timeLeft(AvelOverrideInfo info) {
            boolean isPermanent = info.remainingMillis() < 0L;
            if (isPermanent) {
                return Component.translatable("avel.overrides.permanent");
            }
            String seconds = String.format(Locale.ROOT, SECONDS_FORMAT, info.remainingMillis() / MILLIS_PER_SECOND);
            return Component.translatable("avel.overrides.time_left", seconds);
        }

        @Override
        int height() {
            return DETAIL_LINE_HEIGHT + ROW_HEIGHT;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelModOverridesScreen screen = AvelModOverridesScreen.this;
            renderRowBackground(graphics, x, y, width, this.height(), false);
            screen.renderDetailLine(graphics, x, y, width, this.details);
            int mainLineY = y + DETAIL_LINE_HEIGHT;
            int valueWidth = screen.renderValue(graphics, x + width, mainLineY, this.value, width / 2, this.color);
            screen.renderLabel(graphics, x, mainLineY, width, this.label, this.color, valueWidth);
        }
    }
}
