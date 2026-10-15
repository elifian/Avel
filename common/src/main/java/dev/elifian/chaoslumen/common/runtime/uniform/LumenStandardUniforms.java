package dev.elifian.chaoslumen.common.runtime.uniform;

import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenElementControlImpl;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenSceneControlImpl;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenCameraUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenEyeUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenShadowMatrices;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenShadowReuse;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenViewHistory;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenViewMatrices;
import dev.elifian.chaoslumen.common.runtime.uniform.view.LumenViewUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenCelestialUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenDimensionUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenDynamicLightUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenFogUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenSceneUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenTimeUniforms;
import dev.elifian.chaoslumen.common.runtime.uniform.world.LumenWeatherUniforms;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4fc;
import org.joml.Vector4fc;

public final class LumenStandardUniforms {
    private final LumenTimeUniforms time = new LumenTimeUniforms();
    private final LumenViewUniforms view;
    private final LumenViewHistory mainViewHistory = new LumenViewHistory();
    private final Map<Object, LumenViewHistory> extraViewHistories = new WeakHashMap<>();
    private final LumenCelestialUniforms celestial;
    private final LumenShadowMatrices shadow;
    private final LumenDimensionUniforms dimension;
    private final LumenWeatherUniforms weather;
    private final LumenStatusEffectUniforms statusEffects;
    private final LumenEyeUniforms eye;
    private final LumenFogUniforms fog;
    private final LumenSceneUniforms scene;
    private final LumenDynamicLightUniforms dynamicLights =
            new LumenDynamicLightUniforms(LumenRuntimeManager.get().lights());

    private ClientLevel level;
    private LumenViewMatrices viewMatrices;
    private boolean areDrawDefaultsWritten;
    private boolean isFogWritten;

    public LumenStandardUniforms(LumenPack pack, LumenSceneControlImpl sceneControl,
            LumenElementControlImpl elements, IntSupplier geometryShadowReach, boolean reusesShadowMap) {
        LumenPackConstants constants = pack == null ? LumenPackConstants.EMPTY : pack.constants();
        float sunPathRotationDegrees = constants.number("sunPathRotation", 0.0f);
        this.view = new LumenViewUniforms(constants);
        this.celestial = new LumenCelestialUniforms(sceneControl, sunPathRotationDegrees);
        this.shadow = new LumenShadowMatrices(constants, sunPathRotationDegrees, geometryShadowReach,
                new LumenShadowReuse(reusesShadowMap));
        this.dimension = new LumenDimensionUniforms(sceneControl);
        this.weather = new LumenWeatherUniforms(sceneControl, constants);
        this.statusEffects = new LumenStatusEffectUniforms(sceneControl);
        this.eye = new LumenEyeUniforms(constants, sceneControl);
        this.fog = new LumenFogUniforms(sceneControl);
        this.scene = new LumenSceneUniforms(sceneControl, elements);
    }

    public Matrix4fc shadowModelView() {
        return this.shadow.modelView();
    }

    public Matrix4fc shadowProjection() {
        return this.shadow.projection();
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

    public boolean writeFrameUniforms(LumenFrameWriter frame, LumenFrameInput input, float renderScale,
            int frameCounter, int viewWidth, int viewHeight, boolean isShadowFrame) {
        Minecraft minecraft = Minecraft.getInstance();
        resetHistoryOnLevelChange(minecraft.level);
        writeOneTimeDefaults(frame);
        Camera activeCamera = input.camera != null ? input.camera : minecraft.gameRenderer.getMainCamera();
        float partialTick = input.partialTick;

        this.time.write(frame, input.frameNanos, frameCounter, this.level);
        float frameSeconds = this.time.frameSeconds();
        this.view.write(frame, minecraft, renderScale, viewWidth, viewHeight);
        LumenViewHistory history = historyOfRenderedView();
        LumenViewMatrices viewMatrices = history.viewMatrices;
        LumenCameraUniforms camera = history.camera;
        viewMatrices.write(frame, input, history.hasHistory);
        this.viewMatrices = viewMatrices;
        writeSceneDepthUniforms(frame, null, 0);
        camera.write(frame, activeCamera.getPosition(), history.hasHistory);
        this.celestial.write(frame, this.level, partialTick, viewMatrices);
        boolean drawsShadowMap = this.shadow.write(frame, this.celestial, viewMatrices, camera.position(),
                isShadowFrame);
        this.dimension.write(frame, this.level);
        this.weather.write(frame, minecraft, this.level, partialTick, frameSeconds, camera.position());
        LumenPlayerUniforms.write(frame, minecraft, activeCamera);
        this.statusEffects.write(frame, minecraft, partialTick);
        this.eye.write(frame, minecraft.getCameraEntity(), this.level, partialTick, frameSeconds,
                camera.position());
        this.scene.write(frame);
        this.dynamicLights.write(frame, activeCamera.getPosition(), partialTick);
        this.view.writeCenterDepth(frame, frameSeconds);
        history.hasHistory = true;
        return drawsShadowMap;
    }

    public void writeFogUniforms(LumenFrameWriter frame) {
        this.fog.write(frame);
        this.isFogWritten = true;
    }

    public void writeSceneDepthUniforms(LumenFrameWriter frame, float[] geometryDepthRange, int reach) {
        this.viewMatrices.writeScene(frame, geometryDepthRange);
        frame.scalar("lumenSceneFar", Math.max(this.view.far(), reach));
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
    }

    private LumenViewHistory historyOfRenderedView() {
        Object extraView = LumenRuntimeManager.get().views().renderingViewKey();
        if (extraView == null) {
            return this.mainViewHistory;
        }
        return this.extraViewHistories.computeIfAbsent(extraView, key -> new LumenViewHistory());
    }

    private void writeOneTimeDefaults(LumenFrameWriter frame) {
        if (!this.areDrawDefaultsWritten) {
            this.view.writeDrawDefaults(frame);
            this.areDrawDefaultsWritten = true;
        }
        if (!this.isFogWritten) {
            writeFogUniforms(frame);
        }
    }
}
