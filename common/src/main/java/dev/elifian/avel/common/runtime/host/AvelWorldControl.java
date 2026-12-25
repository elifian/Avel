package dev.elifian.avel.common.runtime.host;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//#endif

public interface AvelWorldControl {
    AvelWorldControl NONE = new AvelWorldControl() {
    };

    default void beginFrame(float partialTick) {
    }

    default void endFrame() {
    }

    /** The player left the level; render thread. */
    default void leaveLevel() {
    }

    default void enterPhase(AvelWorldPhase phase) {
    }

    default void phaseEntered(AvelWorldPhase phase) {
    }

    default AvelElementMode mode(AvelSkyElement element) {
        return AvelElementMode.PACK;
    }

    default float[] spriteTint(AvelSkyElement element) {
        return null;
    }

    default float overrideSceneFloat(AvelSceneValue value, float vanillaValue) {
        return vanillaValue;
    }

    default int overrideSceneInt(AvelSceneValue value, int vanillaValue) {
        return vanillaValue;
    }

    default boolean overrideSceneVec3(AvelSceneValue value, float[] rgb) {
        return false;
    }

    default ResourceLocation overrideSceneTexture(AvelSceneValue value) {
        return null;
    }

    default int materialVersion() {
        return 0;
    }

//#if MC >= 26.3
    //$$ default void prepareModElements(AvelFrameInput frameInput) {
    //$$ }
//$$
    //$$ default void renderModElement(AvelSkyElement element, AvelFrameInput frameInput, RenderPass renderPass) {
    //$$ }
//#else
    default void renderModElement(AvelSkyElement element, AvelFrameInput frameInput) {
    }
//#endif
}
