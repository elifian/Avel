//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.elifian.chaoslumen.common.compat.sodium.config.LumenSodiumConfigEntryPoint;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;
import java.util.Iterator;
import net.caffeinemc.mods.sodium.client.config.structure.Page;
import net.caffeinemc.mods.sodium.client.gui.Colors;
import net.caffeinemc.mods.sodium.client.gui.Dimensioned;
import net.caffeinemc.mods.sodium.client.gui.Layout;
import net.caffeinemc.mods.sodium.client.gui.widgets.PageListWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PageListWidget.class, remap = false)
abstract class PageListWidgetMixin {
    @Unique
    private static final int chaosLumen$DIVIDER_HEIGHT = 16;
    @Unique
    private static final int chaosLumen$LINE_GAP = 4;

    @Shadow
    @Final
    private Reference2ReferenceMap<Page, ?> pageToWidget;

    @Unique
    private Page chaosLumen$firstIntegration;

    @Inject(method = "rebuild", at = @At("HEAD"))
    private void chaosLumen$forgetIntegrationDivider(CallbackInfo ci) {
        this.chaosLumen$firstIntegration = null;
    }

    @WrapOperation(method = "rebuild",
            at = @At(value = "INVOKE", target = "Ljava/util/Iterator;next()Ljava/lang/Object;", ordinal = 1))
    private Object chaosLumen$leaveRoomForIntegrationDivider(Iterator<?> pages, Operation<Object> next,
            @Local(name = "listHeight") LocalIntRef listHeight) {
        Object page = next.call(pages);
        if (this.chaosLumen$firstIntegration == null && page instanceof Page sodiumPage
                && LumenSodiumConfigEntryPoint.isIntegrationPage(sodiumPage.name())) {
            this.chaosLumen$firstIntegration = sodiumPage;
            listHeight.set(listHeight.get() + chaosLumen$DIVIDER_HEIGHT);
        }
        return page;
    }

    @Inject(method = "render", remap = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;disableScissor()V"))
    private void chaosLumen$drawIntegrationDivider(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (this.chaosLumen$firstIntegration == null
                || !(this.pageToWidget.get(this.chaosLumen$firstIntegration) instanceof Dimensioned entry)) {
            return;
        }
        int color = entry instanceof CenteredFlatWidgetAccessor widget ? widget.chaosLumen$theme().themeDarker
                : Colors.FOREGROUND_DISABLED;
        Font font = Minecraft.getInstance().font;
        int top = entry.getY() - chaosLumen$DIVIDER_HEIGHT;
        int textX = entry.getX() + Layout.TEXT_LEFT_PADDING;
        int textY = top + (chaosLumen$DIVIDER_HEIGHT - font.lineHeight) / 2 + 1;
        graphics.drawString(font, LumenSodiumConfigEntryPoint.INTEGRATIONS_TITLE, textX, textY, color);
        int lineLeft = textX + font.width(LumenSodiumConfigEntryPoint.INTEGRATIONS_TITLE) + chaosLumen$LINE_GAP;
        int lineY = top + chaosLumen$DIVIDER_HEIGHT / 2;
        graphics.fill(lineLeft, lineY, entry.getLimitX() - Layout.TEXT_LEFT_PADDING, lineY + 1, color);
    }
}
//#endif
