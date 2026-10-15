//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.config;

import dev.elifian.chaoslumen.common.gui.option.LumenVideoSettings;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.pack.LumenSettingsPreview;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public final class LumenSodiumSliderPreview {
    private static final int PREVIEW_BACKGROUND = 0x80000000;

    private static ControlElement heldSlider;

    private LumenSodiumSliderPreview() {
    }

    public static void hold(ControlElement slider, ResourceLocation option, int value) {
        LumenSettingsPreview preview = LumenRuntimeManager.get().settingsPreview();
        if (option.equals(LumenSodiumConfigEntryPoint.RENDER_SCALE_ID)) {
            preview.showRenderScale(LumenVideoSettings.renderScaleOfStep(value));
        } else if (option.equals(LumenSodiumConfigEntryPoint.UPSCALER_SHARPNESS_ID)) {
            preview.showUpscalerSharpness(value);
        } else {
            return;
        }
        heldSlider = slider;
    }

    public static void release() {
        if (heldSlider != null) {
            heldSlider = null;
            LumenRuntimeManager.get().settingsPreview().clear();
        }
    }

    public static int backgroundColor(ControlElement element, int color) {
        return element == heldSlider ? PREVIEW_BACKGROUND : color;
    }

    public static boolean renderHeldSliderOnly(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (heldSlider == null) {
            return false;
        }
        long window = Minecraft.getInstance().getWindow().getWindow();
        if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            release();
            return false;
        }
        heldSlider.render(graphics, mouseX, mouseY, partialTick);
        return true;
    }
}
//#endif
