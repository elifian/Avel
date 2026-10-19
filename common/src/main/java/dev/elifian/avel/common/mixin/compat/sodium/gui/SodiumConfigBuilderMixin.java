//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.compat.sodium.config.AvelSodiumConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.SodiumConfigBuilder", remap = false)
abstract class SodiumConfigBuilderMixin {
    @Inject(method = "buildPerformancePage", at = @At("RETURN"), require = 0)
    private void avel$addVideoMemory(CallbackInfoReturnable<OptionPageBuilder> cir, @Local(argsOnly = true) ConfigBuilder builder) {
        cir.getReturnValue().addOptionGroup(builder.createOptionGroup()
                .addOption(builder.createExternalButtonOption(Avel.id("video_memory"))
                        .setName(Component.translatable("avel.video.video_memory"))
                        .setTooltip(Component.translatable("avel.video.video_memory.tooltip"))
                        .setScreenConsumer(AvelSodiumConfigEntryPoint.SHOW_VIDEO_MEMORY)));
    }
}
//#endif
