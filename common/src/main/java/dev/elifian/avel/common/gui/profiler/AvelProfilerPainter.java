package dev.elifian.avel.common.gui.profiler;

import dev.elifian.avel.common.api.menu.AvelMenuColor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
//#if MC < 26.3
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
//#endif

/** Colours and drawing shared by the parts of the profiler overlay. The colours ignore the pack's menu theme: the overlay always lies on its own dark panel. */
final class AvelProfilerPainter {
    static final int PANEL_COLOR = 0xA0000000;
    static final int SEPARATOR_COLOR = 0x1AFFFFFF;
    static final int HEADER_COLOR = AvelMenuColor.HEADER.defaultArgb();
    static final int ROW_COLOR = AvelMenuColor.ROW.defaultArgb();
    static final int ACCENT = AvelMenuColor.ACCENT.defaultArgb();
    static final int TEXT_COLOR = AvelMenuColor.TEXT.defaultArgb();
    static final int MUTED_COLOR = AvelMenuColor.MUTED.defaultArgb();
    static final int PADDING = 4;
    static final int HEADER_HEIGHT = 14;
    static final int HEADER_TEXT_Y = 3;
    private static final int RGB_MASK = 0xFFFFFF;
//#if MC < 26.3
    private static final int NO_BACKGROUND = 0;
    /** Above every screen layer; the tooltip goes higher. */
    private static final int Z = 3200;
    private static final Matrix4f TEXT_MATRIX = new Matrix4f();
//#endif

    private AvelProfilerPainter() {
    }

    static MutableComponent colored(MutableComponent text, int argb) {
        return text.withStyle(style -> style.withColor(argb & RGB_MASK));
    }

//#if MC >= 26.3
    //$$ static void fill(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        //$$ graphics.fill(left, top, right, bottom, color);
    //$$ }
//$$
    //$$ static void text(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color) {
        //$$ graphics.drawString(font, text, x, y, color, false);
    //$$ }
//#else
    static void fill(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        graphics.fill(left, top, right, bottom, Z, color);
    }

    static void text(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color) {
        TEXT_MATRIX.set(graphics.pose().last().pose()).translate(0.0F, 0.0F, Z);
        font.drawInBatch(text, x, y, color, false, TEXT_MATRIX, graphics.bufferSource(), Font.DisplayMode.NORMAL, NO_BACKGROUND, LightTexture.FULL_BRIGHT);
    }
//#endif
}
