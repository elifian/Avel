package dev.elifian.avel.common.gui.menu;

import java.util.function.ToDoubleFunction;

record AvelMenuFrame(int width, int height, int clipWidth, float opacity, float guiScale, float mouseX, float mouseY, float seconds, int accentArgb, long nowMillis, ToDoubleFunction<String> optionNumbers, ToDoubleFunction<String> optionHovers) {
}
