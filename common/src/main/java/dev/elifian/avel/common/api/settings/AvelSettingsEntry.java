package dev.elifian.avel.common.api.settings;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * One row of a settings page. Values load when the settings screen opens and are applied only when the player presses
 * Apply, on the render thread; the player can leave without applying.
 */
@ChaosApi.Since("0.1.0")
public sealed interface AvelSettingsEntry {
    Component name();

    Component tooltip();

    record Toggle(Component name, Component tooltip, BooleanSupplier load, Consumer<Boolean> apply) implements AvelSettingsEntry {
        public Toggle {
            requireNamed(name, tooltip);
            Objects.requireNonNull(load, "load");
            Objects.requireNonNull(apply, "apply");
        }
    }

    /** Choice among count values, 0 to count - 1, stepped by clicks; label names a value. */
    record Cycle(Component name, Component tooltip, int count, IntSupplier load, IntConsumer apply, IntFunction<Component> label) implements AvelSettingsEntry {
        public Cycle {
            requireNamed(name, tooltip);
            if (count < 1) throw new IllegalArgumentException("Cycle needs at least one value, got " + count);
            Objects.requireNonNull(load, "load");
            Objects.requireNonNull(apply, "apply");
            Objects.requireNonNull(label, "label");
        }
    }

    /** Integer from min to max in steps of step; max - min must be a multiple of step. */
    record Slider(Component name, Component tooltip, int min, int max, int step, IntSupplier load, IntConsumer apply, IntFunction<Component> label) implements AvelSettingsEntry {
        public Slider {
            requireNamed(name, tooltip);
            if (step < 1 || max <= min || (max - min) % step != 0) {
                throw new IllegalArgumentException("Slider range " + min + ".." + max + " does not split into steps of " + step);
            }
            Objects.requireNonNull(load, "load");
            Objects.requireNonNull(apply, "apply");
            Objects.requireNonNull(label, "label");
        }
    }

    /** Integer slider with an enable checkbox in the same row. */
    record CheckedSlider(Component name, Component tooltip, int min, int max, int step, IntSupplier load, IntConsumer apply,
                         IntFunction<Component> label, BooleanSupplier loadEnabled, Consumer<Boolean> applyEnabled) implements AvelSettingsEntry {
        public CheckedSlider {
            requireNamed(name, tooltip);
            if (step < 1 || max <= min || (max - min) % step != 0) {
                throw new IllegalArgumentException("Slider range " + min + ".." + max + " does not split into steps of " + step);
            }
            Objects.requireNonNull(load, "load");
            Objects.requireNonNull(apply, "apply");
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(loadEnabled, "loadEnabled");
            Objects.requireNonNull(applyEnabled, "applyEnabled");
        }
    }

    /** Button labelled button that opens a screen at once; open gets the settings screen to return to. */
    record Action(Component name, Component tooltip, Component button, Consumer<Screen> open) implements AvelSettingsEntry {
        public Action {
            requireNamed(name, tooltip);
            Objects.requireNonNull(button, "button");
            Objects.requireNonNull(open, "open");
        }
    }

    private static void requireNamed(Component name, Component tooltip) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(tooltip, "tooltip");
    }
}
