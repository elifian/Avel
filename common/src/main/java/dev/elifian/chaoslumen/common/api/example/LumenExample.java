package dev.elifian.chaoslumen.common.api.example;

import dev.elifian.chaoslumen.common.api.LumenApi;

public interface LumenExample {
    String id();

    void enable(LumenApi api);

    void disable(LumenApi api);
}
