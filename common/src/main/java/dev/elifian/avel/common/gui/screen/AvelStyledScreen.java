package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_DARK;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_LIGHT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HOVER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ROW;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_THUMB;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SCROLL_TRACK;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TITLE;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TOOLTIP;

import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.gui.AvelKeys;
import dev.elifian.avel.common.gui.menu.AvelMenuPainter;
import dev.elifian.chaoslib.core.screen.ChaosPalette;
import dev.elifian.chaoslib.core.screen.ChaosStyledScreen;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//#endif

public abstract class AvelStyledScreen extends ChaosStyledScreen {
    /** The settings palette in the colours of the current menu style. */
    public static final ChaosPalette PALETTE = new MenuPalette();
    static final Component PATH_SEPARATOR = Component.literal(" \u203A ");

    private final AvelScreenMenu menu = new AvelScreenMenu(this::menuOptionValue);

    AvelStyledScreen(Component title, Screen parent) {
        super(title, parent, PALETTE);
    }

    @Override
    protected boolean beginFrame(GuiGraphics graphics, int mouseX, int mouseY) {
        return this.menu.beginFrame(graphics, this.font, this.menuScreen(), this.menuPage());
    }

    @Override
    protected void endFrame(GuiGraphics graphics, int mouseX, int mouseY) {
        this.menu.endFrame(graphics, mouseX, mouseY, this.showsWorld(), this.panelRight());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.menu.renderBackground(graphics, mouseX, mouseY, this.showsWorld(), this.panelRight(), () -> super.renderBackground(graphics, mouseX, mouseY, partialTick));
    }

    abstract AvelMenuScreen menuScreen();

    String menuPage() {
        return null;
    }

    String menuOptionValue(String name) {
        return null;
    }

    public static int color(AvelMenuColor color) {
        return AvelMenuPainter.get().color(color);
    }

    @Override
    protected boolean interceptInput() {
        return this.menu.stopPreview();
    }

    @Override
//#if MC >= 26.3
    //$$ protected boolean shortcutPressed(KeyEvent event) {
//#else
    protected boolean shortcutPressed(int keyCode, int scanCode) {
//#endif
        if (this.canPreview() && !(this.getFocused() instanceof EditBox) && AvelKeys.PREVIEW.matches(keyCode, scanCode)) {
            this.togglePreview();
            return true;
        }
        return false;
    }

    void startPreview() {
        this.menu.startPreview();
    }

    void togglePreview() {
        this.startPreview();
    }

    static Component withPreviewKey(Component label) {
        if (AvelKeys.PREVIEW.isUnbound()) return label;
        return Component.translatable("avel.screen.key_hint", label, keyLabel(AvelKeys.PREVIEW));
    }

    public static Component keyLabel(KeyMapping key) {
        String keyName = key.saveString();
        if (Language.getInstance().has(keyName)) return Component.translatable(keyName);
        return Component.literal(keyName.substring(keyName.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT));
    }

    boolean isPreviewing() {
        return this.menu.isPreviewing();
    }

    boolean showsWorld() {
        return this.menu.isPreviewing();
    }

    int panelRight() {
        return 0;
    }

    boolean canPreview() {
        return this.minecraft.level != null;
    }

    private static final class MenuPalette implements ChaosPalette {
        @Override
        public int accent() {
            return color(ACCENT);
        }

        @Override
        public int accentLight() {
            return color(ACCENT_LIGHT);
        }

        @Override
        public int accentDark() {
            return color(ACCENT_DARK);
        }

        @Override
        public int text() {
            return color(TEXT);
        }

        @Override
        public int muted() {
            return color(MUTED);
        }

        @Override
        public int row() {
            return color(ROW);
        }

        @Override
        public int header() {
            return color(HEADER);
        }

        @Override
        public int hover() {
            return color(HOVER);
        }

        @Override
        public int title() {
            return color(TITLE);
        }

        @Override
        public int tooltip() {
            return color(TOOLTIP);
        }

        @Override
        public int scrollTrack() {
            return color(SCROLL_TRACK);
        }

        @Override
        public int scrollThumb() {
            return color(SCROLL_THUMB);
        }
    }
}
