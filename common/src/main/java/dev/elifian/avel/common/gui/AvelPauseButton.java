package dev.elifian.avel.common.gui;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.gui.screen.AvelSettingsScreen;
//#if MC >= 26.3
//$$ import java.util.ArrayList;
//$$ import java.util.Comparator;
//#endif
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
//#if MC >= 1.21.1
import net.minecraft.client.gui.components.Tooltip;
//#endif
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.RenderPipelines;
//#else
import net.minecraft.client.gui.Font;
//#endif

public final class AvelPauseButton extends Button {
    private static final ResourceLocation ICON = Avel.id("textures/gui/pause_button.png");
    private static final Component LABEL = Component.translatable("avel.button.settings");
//#if MC >= 26.3
    //$$ private static final String MODS_KEY = "fml.menu.mods";
//#endif
    private static final List<String> ANCHOR_KEYS = List.of("menu.options", "gui.advancements");
    private static final int SIZE = 20;
    private static final int ICON_SIZE = 16;
    private static final int GAP = 4;
    private static final int MAX_STEPS = 3;

    private AvelPauseButton(Screen screen, int x, int y) {
        super(x, y, SIZE, SIZE, LABEL, button -> openSettings(screen), DEFAULT_NARRATION);
//#if MC >= 1.21.1
        this.setTooltip(Tooltip.create(LABEL));
//#endif
    }

    public static AvelPauseButton place(Screen screen, List<? extends GuiEventListener> children) {
        if (AvelSodiumCompat.isSodiumPresent()) return null;
        List<AbstractWidget> widgets = children.stream()
                .filter(child -> child instanceof AbstractWidget widget && widget.visible)
                .map(AbstractWidget.class::cast)
                .toList();
//#if MC >= 26.3
        //$$ AbstractWidget mods = findByKey(widgets, MODS_KEY);
        //$$ return mods == null ? findFreeSpot(screen, widgets) : insertBefore(screen, widgets, mods);
//#else
        return findFreeSpot(screen, widgets);
//#endif
    }

//#if MC >= 26.3
    //$$ private static AvelPauseButton insertBefore(Screen screen, List<AbstractWidget> widgets, AbstractWidget anchor) {
        //$$ List<AbstractWidget> row = new ArrayList<>(widgets.stream().filter(widget -> widget.getY() == anchor.getY() && widget.getHeight() == anchor.getHeight()).sorted(Comparator.comparingInt(AbstractWidget::getX)).toList());
        //$$ AvelPauseButton button = new AvelPauseButton(screen, 0, anchor.getY());
        //$$ row.add(row.indexOf(anchor), button);
        //$$ int rowWidth = row.stream().mapToInt(AbstractWidget::getWidth).sum() + (row.size() - 1) * GAP;
        //$$ int x = (screen.width - rowWidth) / 2;
        //$$ for (AbstractWidget widget : row) {
            //$$ widget.setX(x);
            //$$ x += widget.getWidth() + GAP;
        //$$ }
        //$$ return button;
    //$$ }
//#endif

    private static AvelPauseButton findFreeSpot(Screen screen, List<AbstractWidget> widgets) {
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
                if (isFree(screen, widgets, right, anchor.getY())) {
                    return new AvelPauseButton(screen, right, anchor.getY());
                }
                int left = rowLeft - GAP - SIZE - offset;
                if (isFree(screen, widgets, left, anchor.getY())) {
                    return new AvelPauseButton(screen, left, anchor.getY());
                }
            }
        }
        return null;
    }

    @Override
//#if MC >= 26.3
    //$$ protected void extractContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        //$$ this.extractDefaultSprite(graphics);
        //$$ int inset = (SIZE - ICON_SIZE) / 2;
        //$$ graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, this.getX() + inset, this.getY() + inset, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
    //$$ }
//#else
    public void renderString(GuiGraphics graphics, Font font, int color) {
        int inset = (SIZE - ICON_SIZE) / 2;
        graphics.blit(ICON, this.getX() + inset, this.getY() + inset, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
    }
//#endif

    private static AbstractWidget findByKey(List<AbstractWidget> widgets, String key) {
        for (AbstractWidget widget : widgets) {
            if (widget.getMessage().getContents() instanceof TranslatableContents translatable && translatable.getKey().equals(key)) {
                return widget;
            }
        }
        return null;
    }

    private static boolean isFree(Screen screen, List<AbstractWidget> widgets, int x, int y) {
        if (x < 0 || y < 0 || x + SIZE > screen.width || y + SIZE > screen.height) {
            return false;
        }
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
}
