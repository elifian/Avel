package dev.elifian.avel.common.profiler;

import java.util.Locale;

/** Consecutive parts of one client frame; each starts where the previous one ends. */
enum AvelFrameStage {
    TICK,
    RENDER,
    WORLD,
    PRESENT;

    String scopeName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
