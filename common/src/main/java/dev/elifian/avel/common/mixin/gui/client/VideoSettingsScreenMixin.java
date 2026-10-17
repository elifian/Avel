package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.screen.AvelPackScreen;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
//#else
//$$ import net.minecraft.client.gui.screens.OptionsSubScreen;
//$$ import net.minecraft.client.gui.screens.VideoSettingsScreen;
//#endif

@Mixin(VideoSettingsScreen.class)
public abstract class VideoSettingsScreenMixin extends OptionsSubScreen {
//#if MC < 1.21.1
    //$$ private static final int SHADER_PACKS_BUTTON_WIDTH = 100;
    //$$ private static final int SCREEN_EDGE_MARGIN = 6;
//#endif

    private VideoSettingsScreenMixin(Screen lastScreen, Options options, Component title) {
        super(lastScreen, options, title);
    }

//#if MC >= 1.21.1
    @Inject(method = "addOptions", at = @At("TAIL"))
    private void avel$addShaderPacksButton(CallbackInfo ci) {
        this.list.addSmall(this.avel$createShaderPacksButton(), null);
    }
//#else
    //$$ @Inject(method = "init", at = @At("TAIL"))
    //$$ private void avel$addShaderPacksButton(CallbackInfo ci) {
        //$$ Button button = this.avel$createShaderPacksButton();
        //$$ button.setWidth(SHADER_PACKS_BUTTON_WIDTH);
        //$$ button.setX(this.width - button.getWidth() - SCREEN_EDGE_MARGIN);
        //$$ button.setY(SCREEN_EDGE_MARGIN);
        //$$ this.addRenderableWidget(button);
    //$$ }
//#endif

    private Button avel$createShaderPacksButton() {
        return Button.builder(Component.translatable("avel.button.shader_packs"),
                button -> this.minecraft.setScreen(new AvelPackScreen(this))).build();
    }
}
