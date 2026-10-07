package dev.elifian.chaoslumen.common.world;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import net.minecraft.resources.ResourceLocation;

public interface LumenWorldControl {
    LumenWorldControl NONE = new LumenWorldControl() {
    };

    default void beginFrame(float partialTick) {
    }

    default void endFrame() {
    }

    default void enterPhase(LumenWorldPhase phase) {
    }

    default void phaseEntered(LumenWorldPhase phase) {
    }

    default LumenElementMode mode(LumenSkyElement element) {
        return LumenElementMode.PACK;
    }

    default void renderModElement(LumenSkyElement element, LumenFrameInput frameInput) {
    }

    default float[] spriteTint(LumenSkyElement element) {
        return null;
    }

    default float overrideSceneFloat(LumenSceneValue value, float vanillaValue) {
        return vanillaValue;
    }

    default int overrideSceneInt(LumenSceneValue value, int vanillaValue) {
        return vanillaValue;
    }

    default boolean overrideSceneVec3(LumenSceneValue value, float[] rgb) {
        return false;
    }

    default ResourceLocation overrideSceneTexture(LumenSceneValue value) {
        return null;
    }

    default int materialVersion() {
        return 0;
    }
}
