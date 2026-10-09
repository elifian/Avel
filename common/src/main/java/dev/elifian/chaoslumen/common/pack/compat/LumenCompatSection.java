package dev.elifian.chaoslumen.common.pack.compat;

import com.google.gson.JsonElement;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;

public record LumenCompatSection<T>(String key, Parser<T> parser, Validator<T> validator) {

    public interface Parser<T> {
        T parse(String origin, JsonElement json);
    }

    public interface Validator<T> {
        String problem(T value, LumenOptionSet packOptions);
    }
}
