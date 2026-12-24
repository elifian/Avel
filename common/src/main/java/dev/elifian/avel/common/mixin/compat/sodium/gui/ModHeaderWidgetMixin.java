//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.gui.screen.AvelSettingsScreen;
import dev.elifian.avel.common.gui.sodium.AvelSodiumConfigEntryPoint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.widgets.OptionListWidget$ModHeaderWidget", remap = false)
abstract class ModHeaderWidgetMixin {
//#if MC >= 26.3
    //$$ @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/VideoSettingsScreen;renderIconWithSpacing(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;IZIIII)I"), require = 0, remap = false)
//#else
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gui/VideoSettingsScreen;renderIconWithSpacing(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;IZIIII)I"), require = 0, remap = false)
//#endif
    private int avel$useHeaderSizedIcon(GuiGraphics graphics, ResourceLocation icon, int color, boolean monochrome, int x, int y, int height, int spacing, Operation<Integer> renderIconWithSpacing) {
        ResourceLocation shownIcon = AvelSettingsScreen.MOD_ICON.equals(icon) ? AvelSodiumConfigEntryPoint.HEADER_ICON : icon;
        return renderIconWithSpacing.call(graphics, shownIcon, color, monochrome, x, y, height, spacing);
    }
}
