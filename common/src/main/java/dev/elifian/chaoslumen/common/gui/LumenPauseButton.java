package dev.elifian.chaoslumen.common.gui;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.gui.screen.LumenPackScreen;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 1.21.1
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumCompat;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
//#endif

public final class LumenPauseButton extends Button {
    private static final ResourceLocation ICON = ChaosLumen.id("textures/gui/pause_button.png");
    private static final Component LABEL = Component.translatable("chaoslumen.button.shader_settings");
    private static final List<String> ANCHOR_KEYS = List.of("gui.advancements", "menu.options");
    private static final int SIZE = 20;
    private static final int ICON_SIZE = 16;
    private static final int GAP = 4;
    private static final int MAX_STEPS = 3;

    private LumenPauseButton(Screen screen, int x, int y) {
        super(x, y, SIZE, SIZE, LABEL, button -> openSettings(screen), DEFAULT_NARRATION);
    }

    public static LumenPauseButton findFreeSpot(Screen screen, List<? extends GuiEventListener> children) {
        List<AbstractWidget> widgets = children.stream()
                .filter(child -> child instanceof AbstractWidget widget && widget.visible)
                .map(AbstractWidget.class::cast)
                .toList();
        for (int step = 0; step < MAX_STEPS; step++) {
            for (String key : ANCHOR_KEYS) {
                AbstractWidget anchor = findByKey(widgets, key);
                if (anchor == null) {
                    continue;
                }
                int rowLeft = anchor.getX();
                int rowRight = right(anchor);
                for (AbstractWidget widget : widgets) {
                    if (widget.getY() == anchor.getY() && right(widget) + GAP >= rowLeft
                            && widget.getX() - GAP <= rowRight) {
                        rowLeft = Math.min(rowLeft, widget.getX());
                        rowRight = Math.max(rowRight, right(widget));
                    }
                }
                int offset = step * (SIZE + GAP);
                int left = rowLeft - GAP - SIZE - offset;
                if (isFree(screen, widgets, left, anchor.getY())) {
                    return new LumenPauseButton(screen, left, anchor.getY());
                }
                int right = rowRight + GAP + offset;
                if (isFree(screen, widgets, right, anchor.getY())) {
                    return new LumenPauseButton(screen, right, anchor.getY());
                }
            }
        }
        return null;
    }

    @Override
    public void renderString(GuiGraphics graphics, Font font, int color) {
        int inset = (SIZE - ICON_SIZE) / 2;
        graphics.blit(ICON, this.getX() + inset, this.getY() + inset, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE,
                ICON_SIZE);
    }

    private static AbstractWidget findByKey(List<AbstractWidget> widgets, String key) {
        for (AbstractWidget widget : widgets) {
            if (widget.getMessage().getContents() instanceof TranslatableContents translatable
                    && translatable.getKey().equals(key)) {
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
            if (x < right(widget) && x + SIZE > widget.getX() && y < widget.getY() + widget.getHeight()
                    && y + SIZE > widget.getY()) {
                return false;
            }
        }
        return true;
    }

    private static int right(AbstractWidget widget) {
        return widget.getX() + widget.getWidth();
    }

    private static void openSettings(Screen screen) {
        Minecraft minecraft = Minecraft.getInstance();
//#if MC >= 1.21.1
        if (LumenSodiumCompat.isSodiumPresent()) {
            minecraft.setScreen(LumenSodiumConfigEntryPoint.createShadersScreen(screen));
            return;
        }
//#endif
        minecraft.setScreen(new LumenPackScreen(screen));
    }
}
