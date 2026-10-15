//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.gui;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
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
    private void chaosLumen$addVideoMemory(ConfigBuilder builder, CallbackInfoReturnable<OptionPageBuilder> cir) {
        cir.getReturnValue().addOptionGroup(builder.createOptionGroup()
                .addOption(builder.createExternalButtonOption(ChaosLumen.id("video_memory"))
                        .setName(Component.translatable("chaoslumen.video.video_memory"))
                        .setTooltip(Component.translatable("chaoslumen.video.video_memory.tooltip"))
                        .setScreenConsumer(LumenSodiumConfigEntryPoint.SHOW_VIDEO_MEMORY)));
    }
}
//#endif
