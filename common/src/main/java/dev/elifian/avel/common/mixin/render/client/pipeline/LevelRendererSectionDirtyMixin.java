package dev.elifian.avel.common.mixin.render.client.pipeline;

import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.runtime.shadow.AvelUnmeshedBlockEntities;
import dev.elifian.avel.common.world.render.AvelWeatherColumns;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.extract.LevelExtractor;
//#else
import net.minecraft.client.renderer.LevelRenderer;
//#endif

//#if MC >= 26.3
//$$ @Mixin(LevelExtractor.class)
//#else
@Mixin(LevelRenderer.class)
//#endif
abstract class LevelRendererSectionDirtyMixin {
    @Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"))
    private void avel$forgetUnmeshedBlockEntities(int sectionX, int sectionY, int sectionZ, boolean playerChanged, CallbackInfo ci) {
        AvelUnmeshedBlockEntities.forget(sectionX, sectionY, sectionZ);
    }

    @Inject(method = "setLevel", at = @At("HEAD"))
    private void avel$leaveLevel(@Nullable ClientLevel level, CallbackInfo ci) {
        if (level == null) {
            AvelWorldFrame.leaveLevel();
            AvelWeatherColumns.forgetLevel();
        }
    }
}
