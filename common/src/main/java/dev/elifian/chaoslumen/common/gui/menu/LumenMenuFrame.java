package dev.elifian.chaoslumen.common.gui.menu;

import java.util.function.ToDoubleFunction;

record LumenMenuFrame(int width, int height, float guiScale, float mouseX, float mouseY, float seconds,
        int accentArgb, long nowMillis, ToDoubleFunction<String> optionNumbers,
        ToDoubleFunction<String> optionHovers) {
}
