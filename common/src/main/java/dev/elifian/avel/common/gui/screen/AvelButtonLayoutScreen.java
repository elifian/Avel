package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_LIGHT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.gui.AvelKeys;
import dev.elifian.avel.common.gui.AvelPauseButton;
import dev.elifian.chaoslib.core.screen.ChaosFlatButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
//#if MC >= 26.3
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

public final class AvelButtonLayoutScreen extends AvelStyledScreen {
    private static final Component TITLE = Component.translatable("avel.button_layout.title");
    private static final Component MOVE_HINT = Component.translatable("avel.button_layout.hint");
    private static final Component RESET = Component.translatable("avel.button_layout.reset");
    private static final int SIZE = AvelPauseButton.SIZE;
    private static final int GAP = AvelPauseButton.GAP;
    private static final int SNAP_DISTANCE = 6;
    private static final int NO_GUIDE = -1;
    private static final int NO_CURSOR = -1;
    private static final int HINT_LINE_HEIGHT = 11;
    private static final int DONE_BUTTON_SLOT = 0;
    private static final int RESET_BUTTON_SLOT = 1;

    private final Screen menu;
    private final List<AbstractWidget> parentWidgets = new ArrayList<>();
    private final List<Snap> horizontalSnaps = new ArrayList<>();
    private final List<Snap> verticalSnaps = new ArrayList<>();
    private AvelPauseButton preview;
    private ChaosFlatButton resetButton;
    private boolean continuesHold = true;
    private boolean isMovingButton;
    private int buttonX;
    private int buttonY;
    private double grabX;
    private double grabY;
    private int guideX = NO_GUIDE;
    private int guideY = NO_GUIDE;

    /** @param menu the pause or title screen whose button is placed; {@code parent} is where Done returns to */
    public AvelButtonLayoutScreen(Screen parent, Screen menu) {
        super(TITLE, parent);
        this.menu = menu;
    }

    @Override
    AvelMenuScreen menuScreen() {
        return AvelMenuScreen.SETTINGS;
    }

    @Override
    boolean canPreview() {
        return false;
    }

    @Override
    protected void init() {
//#if MC >= 26.3
        //$$ this.menu.init(this.width, this.height);
//#else
        this.menu.init(this.minecraft, this.width, this.height);
//#endif
        List<AbstractWidget> widgets = AvelPauseButton.layoutWidgets(this.menu.children());
        ScreenPosition position = AvelPauseButton.position(this.menu, widgets);
        this.buttonX = position == null ? (this.width - SIZE) / 2 : position.x();
        this.buttonY = position == null ? MARGIN : position.y();
        this.preview = AvelPauseButton.preview(this.menu, this.buttonX, this.buttonY);
        this.parentWidgets.clear();
        this.parentWidgets.addAll(widgets);
        this.collectSnaps();
        this.addRenderableWidget(new ChaosFlatButton(this.bottomButtonLeft(DONE_BUTTON_SLOT), this.buttonTop(), BUTTON_WIDTH, BUTTON_HEIGHT, CommonComponents.GUI_DONE, this::onClose));
        this.resetButton = this.addRenderableWidget(new ChaosFlatButton(this.bottomButtonLeft(RESET_BUTTON_SLOT), this.buttonTop(), BUTTON_WIDTH, BUTTON_HEIGHT, RESET, this::resetPosition));
        this.resetButton.active = AvelPauseButton.hasCustomPosition(this.menu);
        if (this.continuesHold && AvelPauseButton.isRightButtonHeld()) {
            this.startMoving(this.buttonX + SIZE / 2.0, this.buttonY + SIZE / 2.0);
        }
        this.continuesHold = false;
    }

    private int bottomButtonLeft(int slotFromRight) {
        return this.width - MARGIN - BUTTON_WIDTH - slotFromRight * (BUTTON_WIDTH + MARGIN);
    }

    private void collectSnaps() {
        this.horizontalSnaps.clear();
        this.verticalSnaps.clear();
        addScreenSnaps(this.horizontalSnaps, this.width);
        addScreenSnaps(this.verticalSnaps, this.height);
        for (AbstractWidget widget : this.parentWidgets) {
            if (widget instanceof AbstractStringWidget) continue;
            addWidgetSnaps(this.horizontalSnaps, widget.getX(), widget.getX() + widget.getWidth());
            addWidgetSnaps(this.verticalSnaps, widget.getY(), widget.getY() + widget.getHeight());
        }
    }

    private static void addScreenSnaps(List<Snap> snaps, int length) {
        snaps.add(new Snap(0, 0));
        snaps.add(new Snap(length - SIZE, length - 1));
        snaps.add(new Snap((length - SIZE) / 2, length / 2));
    }

    private static void addWidgetSnaps(List<Snap> snaps, int start, int end) {
        snaps.add(new Snap(start, start));
        snaps.add(new Snap(end - SIZE, end));
        snaps.add(new Snap(start - GAP - SIZE, start));
        snaps.add(new Snap(end + GAP, end));
    }

    @Override
    protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (AbstractWidget widget : this.parentWidgets) {
            renderWidget(graphics, widget, NO_CURSOR, NO_CURSOR, partialTick);
        }
        if (this.guideX != NO_GUIDE) graphics.fill(this.guideX, 0, this.guideX + 1, this.height, color(ACCENT));
        if (this.guideY != NO_GUIDE) graphics.fill(0, this.guideY, this.width, this.guideY + 1, color(ACCENT));
        this.preview.setX(this.buttonX);
        this.preview.setY(this.buttonY);
        int previewMouseX = this.isMovingButton ? this.buttonX + SIZE / 2 : mouseX;
        int previewMouseY = this.isMovingButton ? this.buttonY + SIZE / 2 : mouseY;
        renderWidget(graphics, this.preview, previewMouseX, previewMouseY, partialTick);
        if (!this.isMovingButton) this.renderHints(graphics);
    }

    private static void renderWidget(GuiGraphics graphics, AbstractWidget widget, int mouseX, int mouseY, float partialTick) {
//#if MC >= 26.3
        //$$ widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
//#else
        widget.render(graphics, mouseX, mouseY, partialTick);
//#endif
    }

    private void renderHints(GuiGraphics graphics) {
        int textWidth = this.width - 2 * MARGIN;
        List<FormattedCharSequence> lines = new ArrayList<>(this.font.split(MOVE_HINT, textWidth));
        if (!AvelKeys.TOGGLE_MENU_BUTTON.isUnbound()) {
            lines.addAll(this.font.split(Component.translatable("avel.button_layout.toggle_hint", keyLabel(AvelKeys.TOGGLE_MENU_BUTTON)), textWidth));
        }
        int y = this.hintTop((lines.size() + 1) * HINT_LINE_HEIGHT);
        graphics.drawCenteredString(this.font, TITLE, this.width / 2, y, color(ACCENT_LIGHT));
        for (int line = 0; line < lines.size(); line++) {
            graphics.drawCenteredString(this.font, lines.get(line), this.width / 2, y + (line + 1) * HINT_LINE_HEIGHT, color(TEXT));
        }
    }

    private int hintTop(int blockHeight) {
        if (this.isHintAreaFree(MARGIN, blockHeight)) return MARGIN;
        int aboveBottomButtons = this.buttonTop() - MARGIN - blockHeight;
        return this.isHintAreaFree(aboveBottomButtons, blockHeight) ? aboveBottomButtons : MARGIN;
    }

    private boolean isHintAreaFree(int top, int height) {
        int bottom = top + height;
        if (this.buttonY < bottom && this.buttonY + SIZE > top) return false;
        for (AbstractWidget widget : this.parentWidgets) {
            if (widget.getY() < bottom && widget.getY() + widget.getHeight() > top) return false;
        }
        return true;
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
//#else
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
//#endif
        if (this.isMovingButton) {
            this.moveButton(mouseX, mouseY);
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
        if (!this.isMovingButton) return super.mouseReleased(mouseX, mouseY, button);
        this.isMovingButton = false;
        this.guideX = NO_GUIDE;
        this.guideY = NO_GUIDE;
        AvelPauseButton.savePosition(this.menu, this.parentWidgets, this.buttonX, this.buttonY);
        this.rebuildWidgets();
        return true;
    }

    private boolean isOverButton(double mouseX, double mouseY) {
        return mouseX >= this.buttonX && mouseX < this.buttonX + SIZE && mouseY >= this.buttonY && mouseY < this.buttonY + SIZE;
    }

    private void startMoving(double mouseX, double mouseY) {
        this.isMovingButton = true;
        this.grabX = mouseX - this.buttonX;
        this.grabY = mouseY - this.buttonY;
    }

    private void moveButton(double mouseX, double mouseY) {
        int x = (int) Math.round(mouseX - this.grabX);
        int y = (int) Math.round(mouseY - this.grabY);
        this.guideX = NO_GUIDE;
        this.guideY = NO_GUIDE;
        if (!Screen.hasShiftDown()) {
            Snap horizontal = nearestSnap(x, this.horizontalSnaps);
            Snap vertical = nearestSnap(y, this.verticalSnaps);
            if (horizontal != null) {
                x = horizontal.position();
                this.guideX = horizontal.guide();
            }
            if (vertical != null) {
                y = vertical.position();
                this.guideY = vertical.guide();
            }
        }
        this.buttonX = Mth.clamp(x, 0, Math.max(0, this.width - SIZE));
        this.buttonY = Mth.clamp(y, 0, Math.max(0, this.height - SIZE));
    }

    private static Snap nearestSnap(int value, List<Snap> snaps) {
        Snap nearest = null;
        int nearestDistance = SNAP_DISTANCE + 1;
        for (Snap snap : snaps) {
            int distance = Math.abs(snap.position() - value);
            if (distance < nearestDistance) {
                nearest = snap;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private void resetPosition() {
        AvelPauseButton.resetPosition(this.menu);
        this.rebuildWidgets();
    }

    private record Snap(int position, int guide) {
    }

//#if MC >= 26.3
    //$$ @Override
    //$$ public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ if (!this.isOverButton(mouseX, mouseY)) return super.mouseClicked(mouseX, mouseY, button);
        //$$ this.startMoving(mouseX, mouseY);
        //$$ return true;
    //$$ }
//#else
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.isOverButton(mouseX, mouseY)) return super.mouseClicked(mouseX, mouseY, button);
        this.startMoving(mouseX, mouseY);
        return true;
    }
//#endif
}
