package dev.elifian.avel.common.compat.sodium.config;

//#if MC >= 1.21.1
import dev.elifian.avel.common.mixin.compat.sodium.gui.SodiumOptionAccessor;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
//#endif
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.config.structure.ExternalButtonOption;
import net.caffeinemc.mods.sodium.client.config.structure.Option;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.caffeinemc.mods.sodium.client.util.Dim2i;
//#else
//$$ import me.jellysquid.mods.sodium.client.gui.options.Option;
//$$ import me.jellysquid.mods.sodium.client.util.Dim2i;
//#endif
import net.minecraft.client.gui.GuiGraphics;
//#if MC >= 1.21.1
import net.minecraft.resources.ResourceLocation;
//#endif

public final class AvelRowCheckbox {
    public static final int SPACE = 16;
//#if MC < 1.21.1
    //$$ public static final int ACCENT_COLOR = 0xFF94E4D3;
//#endif

//#if MC >= 1.21.1
    private static final Map<ResourceLocation, Toggle> SLIDER_TOGGLES = new ConcurrentHashMap<>();
//#endif
    private static final int SIZE = 10;
    private static final int INSET = 2;
    private static final int RIGHT_PADDING = 6;
    private static final int CLICK_MARGIN = 3;
    private static final int DISABLED_COLOR = 0xFFAAAAAA;
    private static final int UNCHECKED_COLOR = 0xFFFFFFFF;

    private AvelRowCheckbox() {
    }

//#if MC >= 1.21.1
    static Toggle addToSlider(ResourceLocation slider, BooleanSupplier isOn, Consumer<Boolean> set) {
        Toggle toggle = new Toggle(isOn, set);
        SLIDER_TOGGLES.put(slider, toggle);
        return toggle;
    }

    public static boolean hasPendingChanges() {
        for (Toggle toggle : SLIDER_TOGGLES.values()) {
            if (toggle.hasPending()) return true;
        }
        return false;
    }

    public static void applyPendingChanges() {
        for (Toggle toggle : SLIDER_TOGGLES.values()) toggle.applyPending();
    }

    public static void discardPendingChanges() {
        for (Toggle toggle : SLIDER_TOGGLES.values()) toggle.discardPending();
    }

    public static Toggle sliderToggle(Option option) {
        return SLIDER_TOGGLES.get(((SodiumOptionAccessor) option).avel$id());
    }

    public static Dim2i scrolledRow(ControlElement element) {
        Dim2i row = element.getDimensions();
        return new Dim2i(row.x(), element.getY(), row.width(), row.height());
    }

    public static boolean isShaderPackRow(Option option) {
        return option instanceof ExternalButtonOption button && button.getCurrentScreenConsumer() == AvelSodiumConfigEntryPoint.OPEN_PACK_PICKER;
    }
//#else
    //$$ public static Toggle sliderToggle(Option<?> option) {
        //$$ return option instanceof AvelCheckedSliderOption slider ? slider.toggle() : null;
    //$$ }
//#endif

    public static void draw(GuiGraphics graphics, Dim2i row, boolean isChecked, boolean isEnabled, int themeColor) {
        int x = row.getLimitX() - RIGHT_PADDING - SIZE;
        int y = row.getCenterY() - SIZE / 2;
        int color = !isEnabled ? DISABLED_COLOR : isChecked ? themeColor : UNCHECKED_COLOR;
        if (isChecked) graphics.fill(x + INSET, y + INSET, x + SIZE - INSET, y + SIZE - INSET, color);
        graphics.renderOutline(x, y, SIZE, SIZE, color);
    }

    public static boolean isOver(Dim2i row, double mouseX, double mouseY) {
        return mouseX >= row.getLimitX() - RIGHT_PADDING - SIZE - CLICK_MARGIN && mouseX < row.getLimitX() && mouseY >= row.y() && mouseY < row.getLimitY();
    }

    public static final class Toggle {
        private final BooleanSupplier isOn;
        private final Consumer<Boolean> set;
        private Boolean pending;

        Toggle(BooleanSupplier isOn, Consumer<Boolean> set) {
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

        boolean hasPending() {
            return this.pending != null;
        }

        void applyPending() {
            if (this.pending != null) {
                this.set.accept(this.pending);
                this.pending = null;
            }
        }

        void discardPending() {
            this.pending = null;
        }
    }
}
