package dev.elifian.avel.common.runtime.uniform;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.scene.AvelElementControlImpl;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import dev.elifian.avel.common.runtime.uniform.view.AvelCameraUniforms;
import dev.elifian.avel.common.runtime.uniform.view.AvelEyeUniforms;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowReuse;
import dev.elifian.avel.common.runtime.uniform.view.AvelViewHistory;
import dev.elifian.avel.common.runtime.uniform.view.AvelViewMatrices;
import dev.elifian.avel.common.runtime.uniform.view.AvelViewUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelCelestialUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelDimensionUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelDynamicLightUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelFogUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelSceneUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelTimeUniforms;
import dev.elifian.avel.common.runtime.uniform.world.AvelWeatherUniforms;
import dev.elifian.avel.common.world.AvelFrameInput;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Vector4fc;

public final class AvelStandardUniforms {
    private final AvelTimeUniforms time = new AvelTimeUniforms();
    private final AvelViewUniforms view;
    private final AvelViewHistory mainViewHistory = new AvelViewHistory();
    private final Map<Object, AvelViewHistory> extraViewHistories = new WeakHashMap<>();
    private final AvelCelestialUniforms celestial;
    private final AvelShadowMatrices shadow;
    private final AvelDimensionUniforms dimension;
    private final AvelWeatherUniforms weather;
    private final AvelStatusEffectUniforms statusEffects;
    private final AvelEyeUniforms eye;
    private final AvelFogUniforms fog;
    private final AvelSceneUniforms scene;
    private final AvelDynamicLightUniforms dynamicLights = new AvelDynamicLightUniforms(AvelRuntimeManager.get().lights());

    private ClientLevel level;
    private AvelViewMatrices viewMatrices;
    private boolean areDrawDefaultsWritten;
    private boolean isFogWritten;

    public AvelStandardUniforms(AvelPack pack, AvelSceneControlImpl sceneControl, AvelElementControlImpl elements, IntSupplier geometryShadowReach, boolean reusesShadowMap) {
        AvelPackConstants constants = pack == null ? AvelPackConstants.EMPTY : pack.constants();
        float sunPathRotationDegrees = constants.number("sunPathRotation", 0.0f);
        this.view = new AvelViewUniforms(constants);
        this.celestial = new AvelCelestialUniforms(sceneControl, sunPathRotationDegrees);
        this.shadow = new AvelShadowMatrices(constants, sunPathRotationDegrees, geometryShadowReach, new AvelShadowReuse(reusesShadowMap));
        this.dimension = new AvelDimensionUniforms(sceneControl);
        this.weather = new AvelWeatherUniforms(sceneControl, constants);
        this.statusEffects = new AvelStatusEffectUniforms(sceneControl);
        this.eye = new AvelEyeUniforms(constants, sceneControl);
        this.fog = new AvelFogUniforms(sceneControl);
        this.scene = new AvelSceneUniforms(sceneControl, elements);
    }

    public AvelShadowMatrices shadowMatrices() {
        return this.shadow;
    }

    public float exposure() {
        return this.scene.exposure();
    }

    public float skyTintCoverage() {
        return this.scene.skyTintCoverage();
    }

    public void recordCenterDepth(float rawDepth) {
        this.view.recordCenterDepth(rawDepth);
    }

    public boolean writeFrameUniforms(AvelFrameWriter frame, AvelFrameInput input, float renderScale, int frameCounter, int viewWidth, int viewHeight, boolean isShadowFrame) {
        Minecraft minecraft = Minecraft.getInstance();
        resetHistoryOnLevelChange(minecraft.level);
        writeOneTimeDefaults(frame);
        Camera activeCamera = input.camera != null ? input.camera : minecraft.gameRenderer.getMainCamera();
        float partialTick = input.partialTick;

        this.time.write(frame, input.frameNanos, frameCounter, this.level);
        float frameSeconds = this.time.frameSeconds();
        this.view.write(frame, minecraft, renderScale, viewWidth, viewHeight);
        AvelViewHistory history = historyOfRenderedView();
        AvelViewMatrices viewMatrices = history.viewMatrices;
        AvelCameraUniforms cameraUniforms = history.camera;
        viewMatrices.write(frame, input, history.hasHistory);
        this.viewMatrices = viewMatrices;
        writeSceneDepthUniforms(frame, null, 0);
        //#if MC >= 26.3
        //$$ cameraUniforms.write(frame, activeCamera.getPosition(), history.hasHistory);
        //#else
        cameraUniforms.write(frame, activeCamera.getPosition(), history.hasHistory);
        //#endif
        this.celestial.write(frame, this.level, partialTick, viewMatrices);
        boolean drawsShadowMap = this.shadow.write(frame, this.celestial, viewMatrices, cameraUniforms.position(), isShadowFrame);
        this.dimension.write(frame, this.level);
        this.weather.write(frame, minecraft, this.level, partialTick, frameSeconds, cameraUniforms.position());
        AvelPlayerUniforms.write(frame, minecraft, activeCamera);
        this.statusEffects.write(frame, minecraft, partialTick);
        this.eye.write(frame, minecraft.getCameraEntity(), this.level, partialTick, frameSeconds, cameraUniforms.position());
        this.scene.write(frame);
        //#if MC >= 26.3
        //$$ this.dynamicLights.write(frame, activeCamera.getPosition(), partialTick);
        //#else
        this.dynamicLights.write(frame, activeCamera.getPosition(), partialTick);
        //#endif
        this.view.writeCenterDepth(frame, frameSeconds);
        history.hasHistory = true;
        return drawsShadowMap;
    }

    public void writeFogUniforms(AvelFrameWriter frame) {
        this.fog.write(frame);
        this.isFogWritten = true;
    }

    public void writeSceneDepthUniforms(AvelFrameWriter frame, float[] geometryDepthRange, int reach) {
        this.viewMatrices.writeScene(frame, geometryDepthRange);
        frame.scalar("avelSceneFar", Math.max(this.view.far(), reach));
    }

    public Vector4fc sceneDepthPlanes() {
        return this.viewMatrices.sceneDepthPlanes();
    }

    private void resetHistoryOnLevelChange(ClientLevel currentLevel) {
        if (currentLevel == this.level) {
            return;
        }
        this.level = currentLevel;
        this.mainViewHistory.reset();
        this.extraViewHistories.clear();
        this.eye.reset();
        this.weather.reset();
        this.view.resetCenterDepthSmoothing();
        this.shadow.reset();
    }

    private AvelViewHistory historyOfRenderedView() {
        //#if MC >= 26.3
        //$$ return this.mainViewHistory;
        //#else
        Object extraView = AvelRuntimeManager.get().views().renderingViewKey();
        if (extraView == null) return this.mainViewHistory;
        return this.extraViewHistories.computeIfAbsent(extraView, key -> new AvelViewHistory());
        //#endif
    }

    private void writeOneTimeDefaults(AvelFrameWriter frame) {
        if (!this.areDrawDefaultsWritten) {
            this.view.writeDrawDefaults(frame);
            this.areDrawDefaultsWritten = true;
        }
        if (!this.isFogWritten) {
            writeFogUniforms(frame);
        }
    }
}
