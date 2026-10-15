//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.config;

import dev.elifian.chaoslumen.common.mixin.compat.sodium.gui.SodiumOptionAccessor;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalButtonOption;
import net.caffeinemc.mods.sodium.client.config.structure.Option;
import net.caffeinemc.mods.sodium.client.gui.Dimensioned;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class LumenRowCheckbox {
    public static final int SPACE = 16;

    private static final Map<ResourceLocation, Toggle> SLIDER_TOGGLES = new ConcurrentHashMap<>();
    private static final int SIZE = 10;
    private static final int INSET = 2;
    private static final int RIGHT_PADDING = 6;
    private static final int CLICK_MARGIN = 3;
    private static final int DISABLED_COLOR = 0xFFAAAAAA;
    private static final int UNCHECKED_COLOR = 0xFFFFFFFF;

    private LumenRowCheckbox() {
    }

    static Toggle addToSlider(ResourceLocation slider, BooleanSupplier isOn, Consumer<Boolean> set) {
        Toggle toggle = new Toggle(isOn, set);
        SLIDER_TOGGLES.put(slider, toggle);
        return toggle;
    }

    public static boolean hasPendingChanges() {
        for (Toggle toggle : SLIDER_TOGGLES.values()) {
            if (toggle.pending != null) {
                return true;
            }
        }
        return false;
    }

    public static void applyPendingChanges() {
        for (Toggle toggle : SLIDER_TOGGLES.values()) {
            if (toggle.pending != null) {
                toggle.set.accept(toggle.pending);
                toggle.pending = null;
            }
        }
    }

    public static void discardPendingChanges() {
        for (Toggle toggle : SLIDER_TOGGLES.values()) {
            toggle.pending = null;
        }
    }

    public static Toggle sliderToggle(Option option) {
        return SLIDER_TOGGLES.get(((SodiumOptionAccessor) option).chaosLumen$id());
    }

    public static boolean isShaderPackRow(Option option) {
        return option instanceof ExternalButtonOption button
                && button.getCurrentScreenConsumer() == LumenSodiumConfigEntryPoint.OPEN_PACK_PICKER;
    }

    public static void draw(GuiGraphics graphics, Dimensioned row, boolean isChecked, boolean isEnabled,
            int themeColor) {
        int x = row.getLimitX() - RIGHT_PADDING - SIZE;
        int y = row.getCenterY() - SIZE / 2;
        int color = !isEnabled ? DISABLED_COLOR : isChecked ? themeColor : UNCHECKED_COLOR;
        if (isChecked) {
            graphics.fill(x + INSET, y + INSET, x + SIZE - INSET, y + SIZE - INSET, color);
        }
        graphics.renderOutline(x, y, SIZE, SIZE, color);
    }

    public static boolean isOver(Dimensioned row, double mouseX, double mouseY) {
        return mouseX >= row.getLimitX() - RIGHT_PADDING - SIZE - CLICK_MARGIN && mouseX < row.getLimitX()
                && mouseY >= row.getY() && mouseY < row.getLimitY();
    }

    public static final class Toggle {
        private final BooleanSupplier isOn;
        private final Consumer<Boolean> set;
        private Boolean pending;

        private Toggle(BooleanSupplier isOn, Consumer<Boolean> set) {
            this.isOn = isOn;
            this.set = set;
        }

        public boolean isChecked() {
            return this.pending != null ? this.pending : this.isOn.getAsBoolean();
        }

        public void flip() {
            boolean checked = !this.isChecked();
            this.pending = checked == this.isOn.getAsBoolean() ? null : checked;
        }
    }
}
//#endif
