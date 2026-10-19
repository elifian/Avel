//#if MC >= 1.21.1
package dev.elifian.avel.common.compat.sodium.config;

import dev.elifian.avel.common.gui.option.AvelVideoSettings;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.pack.AvelSettingsPreview;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class AvelSodiumSliderPreview {
    private static final int PREVIEW_BACKGROUND = 0x80000000;

    private static ControlElement heldSlider;

    private AvelSodiumSliderPreview() {
    }

    public static void hold(ControlElement slider, ResourceLocation option, int value) {
        AvelSettingsPreview preview = AvelRuntimeManager.get().settingsPreview();
        if (option.equals(AvelSodiumConfigEntryPoint.RENDER_SCALE_ID)) {
            preview.showRenderScale(AvelVideoSettings.renderScaleOfStep(value));
        } else if (option.equals(AvelSodiumConfigEntryPoint.UPSCALER_SHARPNESS_ID)) {
            preview.showUpscalerSharpness(value);
        } else {
            return;
        }
        heldSlider = slider;
    }

    public static void release() {
        if (heldSlider != null) {
            heldSlider = null;
            AvelRuntimeManager.get().settingsPreview().clear();
        }
    }

    public static int backgroundColor(ControlElement element, int color) {
        return element == heldSlider ? PREVIEW_BACKGROUND : color;
    }

    public static boolean renderHeldSliderOnly(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (heldSlider == null) return false;
//#if MC >= 26.3
        //$$ heldSlider.extractRenderState(graphics, mouseX, mouseY, partialTick);
//#else
        heldSlider.render(graphics, mouseX, mouseY, partialTick);
//#endif
        return true;
    }
}
//#endif
