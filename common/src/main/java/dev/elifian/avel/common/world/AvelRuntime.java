package dev.elifian.avel.common.world;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.shaders.Uniform;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;

public interface AvelRuntime {
    boolean isActive();

    void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput);

    boolean applyVanillaShader(ShaderInstance shader);

    default void jitterKeptVanillaShader(ShaderInstance shader) {
    }

    void releaseVanillaShader();

    default boolean vanillaShaderMatches(VertexFormat format) {
        return true;
    }

    default ChaosGpuPipeline bindRetainedGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<AvelShaderInjection> injections) {
        return null;
    }

    default ChaosGpuPipeline bindEffectGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<AvelShaderInjection> injections) {
        return null;
    }

    default void releaseChaosGeometry() {
    }

    boolean isRenderingShadow();

    default boolean shouldDrawVanillaEntityShadows() {
        return true;
    }

    default void beginTerrainSetup() {
    }

    boolean shouldDrawClouds();

    boolean shouldDrawSkyObject(SkyObject object);

    boolean shouldDrawOverlay(Overlay overlay);

    AvelTerrainProgram terrainProgram(TerrainLayer layer);

    default boolean interceptVanillaUniform(Uniform uniform) {
        return false;
    }

    default void uploadInterceptedUniforms(VertexBuffer drawnStaticBuffer) {
    }

    default boolean redirectMainTarget() {
        return false;
    }

    default int sceneDepthTexture() {
        return AvelShaderHooks.NO_SCENE_DEPTH;
    }

    default void fitScreenSizeToTargets(ShaderInstance shader) {
    }

    default boolean shouldDrawWeather() {
        return true;
    }

    default boolean shouldSpawnWeatherParticles() {
        return true;
    }

    default boolean allowsDynamicHandLight() {
        return true;
    }

    default float sunPathRotation() {
        return 0.0f;
    }

    default boolean hasSeparateAo() {
        return false;
    }

    default boolean hasDirectionalShading() {
        return true;
    }

    default boolean voxelizesLightBlocks() {
        return false;
    }

    default boolean hasFrustumCulling() {
        return true;
    }

    default boolean separatesEntityDraws() {
        return false;
    }

    default boolean writesWeatherDepth() {
        return false;
    }

    default AvelParticleOrdering particleOrdering() {
        return null;
    }

    default float[] skyObjectTint(SkyObject object) {
        return null;
    }

    default void setCurrentSkyObject(SkyObject object) {
    }

    default boolean beginWeatherMaskOverSkyOverride() {
        return false;
    }

    default void endWeatherMaskOverSkyOverride() {
    }

    default void forceDrawFamily(AvelProgramFamily family) {
    }

    default int copyTranslucentDepth() {
        return 0;
    }

    enum SkyObject {
        SUN,
        MOON,
        STARS,
        SKY_DISC,
        VOID_DISC,
        SUNSET,
        HORIZON
    }

    enum Overlay {
        VIGNETTE,
        UNDERWATER,
        PORTAL
    }

    enum TerrainLayer {
        SOLID,
        CUTOUT_MIPPED,
        CUTOUT,
        TRANSLUCENT,
        TRIPWIRE
    }
}
