package dev.elifian.avel.common.api.example.menu;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.api.menu.AvelMenuContext;
import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import java.time.Duration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class AvelExampleMenuStyle implements AvelExample {
    private static final String OWNER = "avel:example_menu_style";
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

    private final AvelMenuStyle style = AvelMenuStyle.create("gold")
            .color(AvelMenuColor.ACCENT, GOLD)
            .color(AvelMenuColor.ACCENT_LIGHT, 0xFFFFE9B0)
            .color(AvelMenuColor.ACCENT_DARK, 0xFFB08A3A)
            .layer(AvelMenuLayer.texture(TILES).fitting(AvelMenuLayer.Fit.TILE).withOpacity(0.3f))
            .layer(AvelMenuLayer.shader(Avel.id("shaders/example/menu_glow.fsh"))
                    .blending(AvelMenuLayer.Blend.ADD))
            .layer(AvelMenuLayer.custom("gold line", AvelExampleMenuStyle::drawLine)
                    .placed(AvelMenuLayer.Placement.OVERLAY));

    @Override
    public String id() {
        return "menu_style";
    }

    @Override
    public void enable(AvelApi api) {
        api.registerOwner(OWNER);
        api.menuStyles().add(AvelOverride.of(OWNER).fading(FADE, FADE), this.style);
    }

    @Override
    public void disable(AvelApi api) {
        api.menuStyles().remove(OWNER, this.style.id());
    }

    private static void drawLine(GuiGraphics graphics, AvelMenuContext context) {
        int lineWidth = (int) (context.width() * LINE_SHARE);
        int left = (int) (Mth.frac(context.seconds() * LINE_SPEED) * (context.width() + lineWidth)) - lineWidth;
        int alpha = (int) (context.opacity() * 0xFF);
        graphics.fill(left, 0, left + lineWidth, LINE_HEIGHT, alpha << 24 | GOLD & 0xFFFFFF);
    }
}
