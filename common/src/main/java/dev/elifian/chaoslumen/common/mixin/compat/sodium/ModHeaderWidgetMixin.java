//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.widgets.OptionListWidget$ModHeaderWidget", remap = false)
abstract class ModHeaderWidgetMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gui/VideoSettingsScreen;renderIconWithSpacing(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;IZIIII)I"),
            index = 1, require = 0, remap = false)
    private ResourceLocation chaosLumen$useHeaderSizedIcon(ResourceLocation icon) {
        return LumenSodiumConfigEntryPoint.ICON.equals(icon) ? LumenSodiumConfigEntryPoint.HEADER_ICON : icon;
    }
}
//#endif
