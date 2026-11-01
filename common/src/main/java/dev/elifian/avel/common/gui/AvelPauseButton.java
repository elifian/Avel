package dev.elifian.avel.common.gui;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.config.AvelSetting;
import dev.elifian.avel.common.gui.screen.AvelButtonLayoutScreen;
import dev.elifian.avel.common.gui.screen.AvelSettingsScreen;
import dev.elifian.avel.common.gui.screen.AvelStyledScreen;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
//#if MC >= 26.3
//$$ import java.util.Comparator;
//#endif
import java.util.List;
//#if MC >= 1.21.1
import net.minecraft.ChatFormatting;
//#endif
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
//#if MC >= 1.21.1
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.MutableComponent;
//#endif
//#if MC >= 26.3
//$$ import java.util.Comparator;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//$$ import net.minecraft.client.renderer.RenderPipelines;
//#else
import net.minecraft.client.gui.Font;
import org.lwjgl.glfw.GLFW;
//#endif

public final class AvelPauseButton extends Button {
    public static final int SIZE = 20;
    public static final int GAP = 4;
    private static final ResourceLocation ICON = Avel.id("textures/gui/pause_button.png");
    private static final Component LABEL = Component.translatable("avel.button.settings");
    private static final List<String> ANCHOR_KEYS = List.of("menu.options", "gui.advancements");
    private static final int ICON_SIZE = 16;
    private static final int MAX_STEPS = 3;
    private static final String SCREEN_ANCHOR = "screen";
    private static final long HOLD_TO_MOVE_MILLIS = 600L;
    private static final long NOT_HOLDING = -1L;
    private static final int RING_OFFSET = 2;
    private static final int RING_THICKNESS = 2;
    private static final float RING_TRACK_OPACITY = 0.25f;
    private static final int RGB_MASK = 0x00FFFFFF;
    private static final float HOLD_FADE_MILLIS = 120.0f;

    private final Screen screen;
    private final boolean isPreview;
    private long holdStartMillis = NOT_HOLDING;
    private float holdProgress;
    private float holdVisibility;
    private long frameMillis = Util.getMillis();

    private AvelPauseButton(Screen screen, int x, int y, boolean isPreview) {
        super(x, y, SIZE, SIZE, LABEL, button -> openSettings(screen), DEFAULT_NARRATION);
        this.screen = screen;
        this.isPreview = isPreview;
    }

    public static AvelPauseButton preview(Screen screen, int x, int y) {
        return new AvelPauseButton(screen, x, y, true);
    }

    public static boolean isRightButtonHeld() {
//#if MC >= 26.3
        //$$ return Minecraft.getInstance().mouseHandler.isRightPressed();
//#else
        return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), InputConstants.MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
//#endif
    }

    public static boolean isShownOn(Screen screen) {
        return (screen instanceof PauseScreen || screen instanceof TitleScreen) && !AvelSodiumCompat.isSodiumPresent();
    }

    public static AvelPauseButton place(Screen screen, List<? extends GuiEventListener> children) {
        if (!AvelRuntimeManager.get().setting(AvelConfig.MENU_BUTTON_VISIBLE)) return null;
        ScreenPosition position = position(screen, layoutWidgets(children));
        return position == null ? null : new AvelPauseButton(screen, position.x(), position.y(), false);
    }

    public static List<AbstractWidget> layoutWidgets(List<? extends GuiEventListener> children) {
        return children.stream()
                .filter(child -> child instanceof AbstractWidget widget && widget.visible && !(widget instanceof AvelPauseButton))
                .map(AbstractWidget.class::cast)
                .toList();
    }

    public static ScreenPosition position(Screen screen, List<AbstractWidget> widgets) {
        ScreenPosition anchor = anchorPosition(screen, widgets, AvelRuntimeManager.get().setting(anchorSetting(screen)));
        if (anchor != null) {
            int x = anchor.x() + AvelRuntimeManager.get().setting(offsetXSetting(screen));
            int y = anchor.y() + AvelRuntimeManager.get().setting(offsetYSetting(screen));
            return new ScreenPosition(Mth.clamp(x, 0, Math.max(0, screen.width - SIZE)), Mth.clamp(y, 0, Math.max(0, screen.height - SIZE)));
        }
        return defaultPosition(screen, widgets);
    }

    public static boolean hasCustomPosition(Screen screen) {
        return AvelRuntimeManager.get().setting(anchorSetting(screen)) != null;
    }

    public static void savePosition(Screen screen, List<AbstractWidget> widgets, int x, int y) {
        AbstractWidget anchorWidget = nearestAnchor(widgets, x, y);
        String anchorKey = anchorWidget == null ? SCREEN_ANCHOR : translationKey(anchorWidget);
        ScreenPosition anchor = anchorPosition(screen, widgets, anchorKey);
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        manager.setSetting(anchorSetting(screen), anchorKey);
        manager.setSetting(offsetXSetting(screen), x - anchor.x());
        manager.setSetting(offsetYSetting(screen), y - anchor.y());
    }

    public static void resetPosition(Screen screen) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        manager.setSetting(anchorSetting(screen), null);
        manager.setSetting(offsetXSetting(screen), 0);
        manager.setSetting(offsetYSetting(screen), 0);
    }

    public static void toggleVisible() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        manager.setSetting(AvelConfig.MENU_BUTTON_VISIBLE, !manager.setting(AvelConfig.MENU_BUTTON_VISIBLE));
    }

    private static void renderIcon(GuiGraphics graphics, int x, int y) {
        int inset = (SIZE - ICON_SIZE) / 2;
//#if MC >= 26.3
        //$$ graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, x + inset, y + inset, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
//#else
        graphics.blit(ICON, x + inset, y + inset, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
//#endif
    }

    private static AvelSetting<String> anchorSetting(Screen screen) {
        return screen instanceof TitleScreen ? AvelConfig.TITLE_BUTTON_ANCHOR : AvelConfig.PAUSE_BUTTON_ANCHOR;
    }

    private static AvelSetting<Integer> offsetXSetting(Screen screen) {
        return screen instanceof TitleScreen ? AvelConfig.TITLE_BUTTON_OFFSET_X : AvelConfig.PAUSE_BUTTON_OFFSET_X;
    }

    private static AvelSetting<Integer> offsetYSetting(Screen screen) {
        return screen instanceof TitleScreen ? AvelConfig.TITLE_BUTTON_OFFSET_Y : AvelConfig.PAUSE_BUTTON_OFFSET_Y;
    }

    private static ScreenPosition anchorPosition(Screen screen, List<AbstractWidget> widgets, String anchorKey) {
        if (anchorKey == null) return null;
        if (anchorKey.equals(SCREEN_ANCHOR)) return new ScreenPosition(screen.width / 2, screen.height / 2);
        AbstractWidget anchor = findByKey(widgets, anchorKey);
        return anchor == null ? null : new ScreenPosition(anchor.getX(), anchor.getY());
    }

    private static AbstractWidget nearestAnchor(List<AbstractWidget> widgets, int x, int y) {
        double centerX = x + SIZE / 2.0;
        double centerY = y + SIZE / 2.0;
        AbstractWidget nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (AbstractWidget widget : widgets) {
            String key = translationKey(widget);
            if (key == null || widget instanceof AbstractStringWidget || findByKey(widgets, key) != widget) continue;
            double distanceX = Math.max(0.0, Math.max(widget.getX() - centerX, centerX - right(widget)));
            double distanceY = Math.max(0.0, Math.max(widget.getY() - centerY, centerY - widget.getY() - widget.getHeight()));
            double distance = distanceX * distanceX + distanceY * distanceY;
            if (distance < nearestDistance) {
                nearest = widget;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private static ScreenPosition findFreeSpot(Screen screen, List<AbstractWidget> widgets) {
        for (int step = 0; step < MAX_STEPS; step++) {
            for (String key : ANCHOR_KEYS) {
                AbstractWidget anchor = findByKey(widgets, key);
                if (anchor == null) continue;
                int rowLeft = anchor.getX();
                int rowRight = right(anchor);
                for (AbstractWidget widget : widgets) {
                    if (widget.getY() == anchor.getY() && right(widget) + GAP >= rowLeft && widget.getX() - GAP <= rowRight) {
                        rowLeft = Math.min(rowLeft, widget.getX());
                        rowRight = Math.max(rowRight, right(widget));
                    }
                }
                int offset = step * (SIZE + GAP);
                int right = rowRight + GAP + offset;
                if (isFree(screen, widgets, right, anchor.getY())) return new ScreenPosition(right, anchor.getY());
                int left = rowLeft - GAP - SIZE - offset;
                if (isFree(screen, widgets, left, anchor.getY())) return new ScreenPosition(left, anchor.getY());
            }
        }
        return null;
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
        if (button != InputConstants.MOUSE_BUTTON_RIGHT || !this.isMouseOver(mouseX, mouseY)) return super.mouseClicked(mouseX, mouseY, button);
        this.holdStartMillis = Util.getMillis();
        return false;
    }

    private void renderContents(GuiGraphics graphics) {
//#if MC >= 1.21.1
        if (!this.isPreview) this.setTooltip(Screen.hasShiftDown() ? this.detailedTooltip : this.shortTooltip);
//#endif
        this.renderHoldState(graphics);
    }

    @Override
    public boolean isHoveredOrFocused() {
        return false;
    }

    private void renderHoldState(GuiGraphics graphics) {
        long now = Util.getMillis();
        float step = (now - this.frameMillis) / HOLD_FADE_MILLIS;
        this.frameMillis = now;
        if (this.holdStartMillis != NOT_HOLDING && (!this.isHovered() || !isRightButtonHeld())) this.holdStartMillis = NOT_HOLDING;
        boolean isHolding = this.holdStartMillis != NOT_HOLDING;
        if (isHolding) this.holdProgress = Math.min(1.0f, (now - this.holdStartMillis) / (float) HOLD_TO_MOVE_MILLIS);
        boolean isHighlighted = super.isHoveredOrFocused();
        this.holdVisibility = isHighlighted ? Mth.clamp(this.holdVisibility + (isHolding ? step : -step), 0.0f, 1.0f) : 0.0f;
        if (isHighlighted && this.active) this.renderHighlight(graphics, 1.0f - this.holdVisibility);
        renderIcon(graphics, this.getX(), this.getY());
        if (this.holdVisibility > 0.0f) this.renderHoldRing(graphics);
        if (!isHolding || this.holdProgress < 1.0f) return;
        this.holdStartMillis = NOT_HOLDING;
        Minecraft.getInstance().setScreen(new AvelButtonLayoutScreen(this.screen));
    }

    private void renderHoldRing(GuiGraphics graphics) {
        int left = this.getX() - RING_OFFSET;
        int top = this.getY() - RING_OFFSET;
        int right = this.getX() + this.getWidth() + RING_OFFSET;
        int bottom = this.getY() + this.getHeight() + RING_OFFSET;
        int accent = AvelStyledScreen.color(ACCENT);
        renderRing(graphics, left, top, right, bottom, 1.0f, withOpacity(accent, RING_TRACK_OPACITY * this.holdVisibility));
        renderRing(graphics, left, top, right, bottom, this.holdProgress, withOpacity(accent, this.holdVisibility));
    }

    private static int withOpacity(int color, float opacity) {
        return (int) ((color >>> 24) * opacity) << 24 | color & RGB_MASK;
    }

    private static void renderRing(GuiGraphics graphics, int left, int top, int right, int bottom, float progress, int color) {
        int width = right - left;
        int height = bottom - top;
        int remaining = Math.round(progress * (2 * (width + height) - 4 * RING_THICKNESS));
        int run = Math.min(remaining, width);
        graphics.fill(left, top, left + run, top + RING_THICKNESS, color);
        remaining -= run;
        run = Math.min(remaining, height - RING_THICKNESS);
        graphics.fill(right - RING_THICKNESS, top + RING_THICKNESS, right, top + RING_THICKNESS + run, color);
        remaining -= run;
        run = Math.min(remaining, width - RING_THICKNESS);
        graphics.fill(right - RING_THICKNESS - run, bottom - RING_THICKNESS, right - RING_THICKNESS, bottom, color);
        remaining -= run;
        run = Math.min(remaining, height - 2 * RING_THICKNESS);
        graphics.fill(left, bottom - RING_THICKNESS - run, left + RING_THICKNESS, bottom - RING_THICKNESS, color);
    }

    private static AbstractWidget findByKey(List<AbstractWidget> widgets, String key) {
        for (AbstractWidget widget : widgets) {
            if (key.equals(translationKey(widget))) return widget;
        }
        return null;
    }

    private static String translationKey(AbstractWidget widget) {
        return widget.getMessage().getContents() instanceof TranslatableContents translatable ? translatable.getKey() : null;
    }

    private static boolean isFree(Screen screen, List<AbstractWidget> widgets, int x, int y) {
        if (x < 0 || y < 0 || x + SIZE > screen.width || y + SIZE > screen.height) return false;
        for (AbstractWidget widget : widgets) {
            if (x < right(widget) && x + SIZE > widget.getX() && y < widget.getY() + widget.getHeight() && y + SIZE > widget.getY()) {
                return false;
            }
        }
        return true;
    }

    private static int right(AbstractWidget widget) {
        return widget.getX() + widget.getWidth();
    }

    private static void openSettings(Screen screen) {
        Minecraft.getInstance().setScreen(new AvelSettingsScreen(screen));
    }

//#if MC >= 26.3
    //$$ private static final String MODS_KEY = "fml.menu.mods";
//$$
    //$$ private static ScreenPosition insertBefore(Screen screen, List<AbstractWidget> widgets, AbstractWidget anchor) {
        //$$ List<AbstractWidget> row = widgets.stream().filter(widget -> widget.getY() == anchor.getY() && widget.getHeight() == anchor.getHeight()).sorted(Comparator.comparingInt(AbstractWidget::getX)).toList();
        //$$ int rowWidth = row.stream().mapToInt(AbstractWidget::getWidth).sum() + SIZE + row.size() * GAP;
        //$$ int x = (screen.width - rowWidth) / 2;
        //$$ int buttonX = x;
        //$$ for (AbstractWidget widget : row) {
            //$$ if (widget == anchor) {
                //$$ buttonX = x;
                //$$ x += SIZE + GAP;
            //$$ }
            //$$ widget.setX(x);
            //$$ x += widget.getWidth() + GAP;
        //$$ }
        //$$ return new ScreenPosition(buttonX, anchor.getY());
    //$$ }
//$$
    //$$ private void renderHighlight(GuiGraphics graphics, float opacity) {
        //$$ if (opacity <= 0.0f) return;
        //$$ graphics.blitSprite(RenderPipelines.GUI_TEXTURED, HIGHLIGHTED_SPRITE, this.getX(), this.getY(), this.getWidth(), this.getHeight(), opacity * this.alpha);
    //$$ }
//#elseif MC >= 1.21.1
    private void renderHighlight(GuiGraphics graphics, float opacity) {
        if (opacity <= 0.0f) return;
        graphics.setColor(1.0f, 1.0f, 1.0f, opacity * this.alpha);
        graphics.blitSprite(HIGHLIGHTED_SPRITE, this.getX(), this.getY(), this.getWidth(), this.getHeight());
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
//#else
    //$$ private void renderHighlight(GuiGraphics graphics, float opacity) {
        //$$ if (opacity <= 0.0f) return;
        //$$ graphics.setColor(1.0f, 1.0f, 1.0f, opacity * this.alpha);
        //$$ graphics.blitNineSliced(WIDGETS_LOCATION, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 20, 4, 200, 20, 0, HIGHLIGHTED_TEXTURE_Y);
        //$$ graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    //$$ }
//#endif

//#if MC >= 1.21.1
    private static final ResourceLocation HIGHLIGHTED_SPRITE = ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private final Tooltip shortTooltip = Tooltip.create(shortTooltip());
    private final Tooltip detailedTooltip = Tooltip.create(detailedTooltip());

    private static Component shortTooltip() {
        return Component.empty().append(LABEL).append("\n").append(Component.translatable("avel.button.settings.more").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component detailedTooltip() {
        MutableComponent tooltip = Component.empty().append(LABEL).append("\n").append(action(Component.translatable("avel.button.settings.hold_right"), "avel.button.settings.move"));
        if (AvelKeys.TOGGLE_MENU_BUTTON.isUnbound()) return tooltip;
        return tooltip.append("\n").append(action(AvelStyledScreen.keyLabel(AvelKeys.TOGGLE_MENU_BUTTON), "avel.button.settings.hide"));
    }

    private static Component action(Component input, String descriptionKey) {
        return Component.translatable("avel.button.settings.action", input.copy().withStyle(ChatFormatting.YELLOW), Component.translatable(descriptionKey)).withStyle(ChatFormatting.GRAY);
    }
//#else
    //$$ private static final int HIGHLIGHTED_TEXTURE_Y = 86;
//#endif

//#if MC >= 26.3
    //$$ private static ScreenPosition defaultPosition(Screen screen, List<AbstractWidget> widgets) {
        //$$ AbstractWidget mods = findByKey(widgets, MODS_KEY);
        //$$ return mods == null ? findFreeSpot(screen, widgets) : insertBefore(screen, widgets, mods);
    //$$ }
//$$
    //$$ @Override
    //$$ protected void extractContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        //$$ this.extractDefaultSprite(graphics);
        //$$ this.renderContents(graphics);
    //$$ }
//#else
    private static ScreenPosition defaultPosition(Screen screen, List<AbstractWidget> widgets) {
        return findFreeSpot(screen, widgets);
    }

    @Override
    public void renderString(GuiGraphics graphics, Font font, int color) {
        this.renderContents(graphics);
    }
//#endif
}
