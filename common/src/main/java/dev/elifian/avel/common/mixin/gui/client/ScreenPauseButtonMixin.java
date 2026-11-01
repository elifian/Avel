package dev.elifian.avel.common.mixin.gui.client;

import dev.elifian.avel.common.gui.AvelKeys;
import dev.elifian.avel.common.gui.AvelPauseButton;
import java.util.List;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC < 26.3
import net.minecraft.client.Minecraft;
//#endif
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//#endif

@Mixin(value = Screen.class, priority = 1100)
abstract class ScreenPauseButtonMixin {
    @Shadow
    @Final
    private List<GuiEventListener> children;

    @Shadow
    protected abstract GuiEventListener addRenderableWidget(GuiEventListener widget);

    @Shadow
    protected abstract void removeWidget(GuiEventListener widget);

    @Inject(method = "rebuildWidgets", at = @At("TAIL"))
    private void avel$addPauseButtonOnRebuild(CallbackInfo ci) {
        this.avel$addPauseButton();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
//#if MC >= 26.3
    //$$ private void avel$toggleMenuButton(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
//#else
    private void avel$toggleMenuButton(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
//#endif
        if (!AvelPauseButton.isShownOn((Screen) (Object) this) || !AvelKeys.TOGGLE_MENU_BUTTON.matches(keyCode, scanCode)) {
            return;
        }
        AvelPauseButton.toggleVisible();
        this.avel$addPauseButton();
        cir.setReturnValue(true);
    }

    @Unique
    private void avel$addPauseButton() {
        Screen screen = (Screen) (Object) this;
        if (!AvelPauseButton.isShownOn(screen)) return;
        for (GuiEventListener child : List.copyOf(this.children)) {
            if (child instanceof AvelPauseButton) this.removeWidget(child);
        }
        AvelPauseButton button = AvelPauseButton.place(screen, this.children);
        if (button != null) this.addRenderableWidget(button);
    }

//#if MC >= 26.3
    //$$ @Inject(method = "init(II)V", at = @At("TAIL"))
    //$$ private void avel$addPauseButtonOnInit(int width, int height, CallbackInfo ci) {
        //$$ this.avel$addPauseButton();
    //$$ }
//#else
    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("TAIL"))
    private void avel$addPauseButtonOnInit(Minecraft minecraft, int width, int height, CallbackInfo ci) {
        this.avel$addPauseButton();
    }
//#endif
}
