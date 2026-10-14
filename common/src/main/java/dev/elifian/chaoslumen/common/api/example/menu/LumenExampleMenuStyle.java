package dev.elifian.chaoslumen.common.api.example.menu;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuColor;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuContext;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuLayer;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyle;
import java.time.Duration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class LumenExampleMenuStyle implements LumenExample {
    private static final String OWNER = "chaoslumen:example_menu_style";
    private static final Duration FADE = Duration.ofMillis(600);
//#if MC >= 1.21.1
    private static final ResourceLocation TILES = ResourceLocation.withDefaultNamespace(
            "textures/block/deepslate_tiles.png");
//#else
    //$$ private static final ResourceLocation TILES = new ResourceLocation("textures/block/deepslate_tiles.png");
//#endif
    private static final int GOLD = 0xFFFFC857;
    private static final int LINE_HEIGHT = 1;
    private static final float LINE_SPEED = 0.25f;
    private static final float LINE_SHARE = 0.3f;

    private final LumenMenuStyle style = LumenMenuStyle.create("gold")
            .color(LumenMenuColor.ACCENT, GOLD)
            .color(LumenMenuColor.ACCENT_LIGHT, 0xFFFFE9B0)
            .color(LumenMenuColor.ACCENT_DARK, 0xFFB08A3A)
            .layer(LumenMenuLayer.texture(TILES).fitting(LumenMenuLayer.Fit.TILE).withOpacity(0.3f))
            .layer(LumenMenuLayer.shader(ChaosLumen.id("shaders/example/menu_glow.fsh"))
                    .blending(LumenMenuLayer.Blend.ADD))
            .layer(LumenMenuLayer.custom("gold line", LumenExampleMenuStyle::drawLine)
                    .placed(LumenMenuLayer.Placement.OVERLAY));

    @Override
    public String id() {
        return "menu_style";
    }

    @Override
    public void enable(LumenApi api) {
        api.registerOwner(OWNER);
        api.menuStyles().add(LumenOverride.of(OWNER).fading(FADE, FADE), this.style);
    }

    @Override
    public void disable(LumenApi api) {
        api.menuStyles().remove(OWNER, this.style.id());
    }

    private static void drawLine(GuiGraphics graphics, LumenMenuContext context) {
        int lineWidth = (int) (context.width() * LINE_SHARE);
        int left = (int) (Mth.frac(context.seconds() * LINE_SPEED) * (context.width() + lineWidth)) - lineWidth;
        int alpha = (int) (context.opacity() * 0xFF);
        graphics.fill(left, 0, left + lineWidth, LINE_HEIGHT, alpha << 24 | GOLD & 0xFFFFFF);
    }
}
