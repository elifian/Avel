package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.AvelPauseButton;
import java.util.List;
//#if MC < 26.3
import net.minecraft.client.Minecraft;
//#endif
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Screen.class, priority = 1100)
abstract class ScreenPauseButtonMixin {
    @Shadow
    @Final
    private List<GuiEventListener> children;

    @Shadow
    protected abstract GuiEventListener addRenderableWidget(GuiEventListener widget);

    @Shadow
    protected abstract void removeWidget(GuiEventListener widget);

//#if MC >= 26.3
    //$$ @Inject(method = "init(II)V", at = @At("TAIL"))
    //$$ private void avel$addPauseButtonOnInit(int width, int height, CallbackInfo ci) {
//#else
    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("TAIL"))
    private void avel$addPauseButtonOnInit(Minecraft minecraft, int width, int height, CallbackInfo ci) {
//#endif
        this.avel$addPauseButton();
    }

    @Inject(method = "rebuildWidgets", at = @At("TAIL"))
    private void avel$addPauseButtonOnRebuild(CallbackInfo ci) {
        this.avel$addPauseButton();
    }

    @Unique
    private void avel$addPauseButton() {
        Screen screen = (Screen) (Object) this;
        if (!(screen instanceof PauseScreen || screen instanceof TitleScreen)) return;
        for (GuiEventListener child : List.copyOf(this.children)) {
            if (child instanceof AvelPauseButton) this.removeWidget(child);
        }
        AvelPauseButton button = AvelPauseButton.place(screen, this.children);
        if (button != null) this.addRenderableWidget(button);
    }
}
