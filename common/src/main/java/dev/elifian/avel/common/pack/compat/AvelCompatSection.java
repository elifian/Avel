package dev.elifian.avel.common.pack.compat;

import com.google.gson.JsonElement;
import dev.elifian.avel.common.pack.option.AvelOptionSet;

public record AvelCompatSection<T>(String key, Parser<T> parser, Validator<T> validator) {

    public interface Parser<T> {
        T parse(String origin, JsonElement json);
    }

    public interface Validator<T> {
        String problem(T value, AvelOptionSet packOptions);
    }
}
