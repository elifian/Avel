package dev.elifian.avel.common.gui.option;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class AvelSettingsChanges {
    private final List<Value<?>> values = new ArrayList<>();

    <T> Value<T> track(T loaded, Consumer<T> apply) {
        Value<T> value = new Value<>(loaded, apply);
        this.values.add(value);
        return value;
    }

    public boolean hasChanges() {
        for (Value<?> value : this.values) {
            if (value.isChanged()) return true;
        }
        return false;
    }

    public void apply() {
        for (Value<?> value : this.values) value.commit();
        AvelVideoSettings.get().commit();
    }

    static final class Value<T> {
        private final Consumer<T> apply;
        private T loaded;
        private T pending;

        private Value(T loaded, Consumer<T> apply) {
            this.apply = apply;
            this.loaded = loaded;
            this.pending = loaded;
        }

        T get() {
            return this.pending;
        }

        void set(T value) {
            this.pending = value;
        }

        boolean isChanged() {
            return !this.pending.equals(this.loaded);
        }

        private void commit() {
            if (this.isChanged()) {
                this.apply.accept(this.pending);
                this.loaded = this.pending;
            }
        }
    }
}
