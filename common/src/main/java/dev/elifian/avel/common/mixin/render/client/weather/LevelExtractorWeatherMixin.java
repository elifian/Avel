//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.weather;

import dev.elifian.avel.common.world.render.AvelWeatherColumns;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorWeatherMixin {
    @Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"))
    private void avel$forgetWeatherColumnsAroundSection(int sectionX, int sectionY, int sectionZ, boolean playerChanged, CallbackInfo ci) {
        AvelWeatherColumns.onSectionOrNeighborsChanged(sectionX, sectionZ);
    }
}
