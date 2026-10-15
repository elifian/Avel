//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.gui;

import net.caffeinemc.mods.sodium.client.gui.ButtonTheme;
import net.caffeinemc.mods.sodium.client.gui.widgets.CenteredFlatWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CenteredFlatWidget.class, remap = false)
public interface CenteredFlatWidgetAccessor {
    @Accessor("theme")
    ButtonTheme chaosLumen$theme();
}
//#endif
