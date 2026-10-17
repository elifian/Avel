package dev.elifian.avel.common.api.example;

import dev.elifian.avel.common.api.AvelApi;

public interface AvelExample {
    String id();

    void enable(AvelApi api);

    void disable(AvelApi api);
}
