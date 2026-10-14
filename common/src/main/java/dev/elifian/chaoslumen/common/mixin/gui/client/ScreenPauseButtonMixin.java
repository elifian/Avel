package dev.elifian.chaoslumen.common.mixin.gui.client;

import dev.elifian.chaoslumen.common.gui.LumenPauseButton;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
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
    protected abstract <T extends GuiEventListener & Renderable & NarratableEntry> T addRenderableWidget(T widget);

    @Shadow
    protected abstract void removeWidget(GuiEventListener widget);

    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("TAIL"))
    private void chaosLumen$addPauseButtonOnInit(Minecraft minecraft, int width, int height, CallbackInfo ci) {
        this.chaosLumen$addPauseButton();
    }

    @Inject(method = "rebuildWidgets", at = @At("TAIL"))
    private void chaosLumen$addPauseButtonOnRebuild(CallbackInfo ci) {
        this.chaosLumen$addPauseButton();
    }

    @Unique
    private void chaosLumen$addPauseButton() {
        Screen screen = (Screen) (Object) this;
        if (!(screen instanceof PauseScreen)) {
            return;
        }
        for (GuiEventListener child : List.copyOf(this.children)) {
            if (child instanceof LumenPauseButton) {
                this.removeWidget(child);
            }
        }
        LumenPauseButton button = LumenPauseButton.findFreeSpot(screen, this.children);
        if (button != null) {
            this.addRenderableWidget(button);
        }
    }
}
