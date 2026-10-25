package dev.elifian.avel.common.gui.option;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public sealed interface AvelSettingsOption {
    Component name();

    Component tooltip();

    AvelImpact impact();

    boolean isActive();

    boolean isChanged();

    record Toggle(Component name, Component tooltip, AvelImpact impact, BooleanSupplier value, Consumer<Boolean> apply, BooleanSupplier changed) implements AvelSettingsOption {
        @Override
        public boolean isActive() {
            return true;
        }

        @Override
        public boolean isChanged() {
            return this.changed.getAsBoolean();
        }
    }

    record Slider(Component name, Component tooltip, AvelImpact impact, BooleanSupplier active, DoubleSupplier position, DoubleFunction<Component> label, DoubleConsumer apply, BooleanSupplier checked, Consumer<Boolean> check, DoubleConsumer preview, BooleanSupplier changed) implements AvelSettingsOption {
        public boolean hasCheckBox() {
            return this.checked != null;
        }

        public boolean hasPreview() {
            return this.preview != null;
        }

        @Override
        public boolean isActive() {
            return this.active.getAsBoolean() && (!this.hasCheckBox() || this.checked.getAsBoolean());
        }

        @Override
        public boolean isChanged() {
            return this.changed.getAsBoolean();
        }
    }

    record Cycle(Component name, Component tooltip, AvelImpact impact, BooleanSupplier active, Supplier<Component> label, IntConsumer step, BooleanSupplier checked, Consumer<Boolean> check, BooleanSupplier changed) implements AvelSettingsOption {
        public boolean hasCheckBox() {
            return this.checked != null;
        }

        @Override
        public boolean isActive() {
            return this.active.getAsBoolean() && (!this.hasCheckBox() || this.checked.getAsBoolean());
        }

        @Override
        public boolean isChanged() {
            return this.changed.getAsBoolean();
        }
    }

    record Action(Component name, Component tooltip, AvelImpact impact, BooleanSupplier active, Supplier<Component> label, Consumer<Screen> open, BooleanSupplier checked, Runnable check, boolean isHighlighted, BooleanSupplier changed) implements AvelSettingsOption {
        public boolean hasCheckBox() {
            return this.checked != null;
        }

        @Override
        public boolean isActive() {
            return this.active.getAsBoolean();
        }

        @Override
        public boolean isChanged() {
            return this.changed.getAsBoolean();
        }
    }
}
