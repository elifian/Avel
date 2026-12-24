package dev.elifian.avel.common.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AvelGraphSizeTest {
    @Test
    void scaledSizeRoundsByItsRuleAndKeepsOnePixel() {
        AvelGraphSize.Scaled nearest = new AvelGraphSize.Scaled(0.5f, 0.01f);
        AvelGraphSize.Scaled down = new AvelGraphSize.Scaled(0.5f, 0.01f, AvelGraphSize.Rounding.DOWN);

        assertEquals(960, nearest.width(1919));
        assertEquals(959, down.width(1919));
        assertEquals(1, nearest.height(20));
        assertEquals(1, down.height(0));
    }
}
