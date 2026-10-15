package dev.elifian.chaoslumen.common.world;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.shaders.Uniform;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenParticleOrdering;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;

public interface LumenRuntime {
    boolean isActive();

    void enterPhase(LumenWorldPhase phase, LumenFrameInput frameInput);

    boolean applyVanillaShader(ShaderInstance shader);

    default void jitterKeptVanillaShader(ShaderInstance shader) {
    }

    void releaseVanillaShader();

    default boolean vanillaShaderMatches(VertexFormat format) {
        return true;
    }

    default ChaosGpuPipeline bindRetainedGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<LumenShaderInjection> injections) {
        return null;
    }

    default ChaosGpuPipeline bindEffectGeometry(ChaosGpuRenderPass pass, ShaderInstance shader,
            List<LumenShaderInjection> injections) {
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

    LumenTerrainProgram terrainProgram(TerrainLayer layer);

    default boolean interceptVanillaUniform(Uniform uniform) {
        return false;
    }

    default void uploadInterceptedUniforms(VertexBuffer drawnStaticBuffer) {
    }

    default boolean redirectMainTarget() {
        return false;
    }

    default int sceneDepthTexture() {
        return LumenShaderHooks.NO_SCENE_DEPTH;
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

    default LumenParticleOrdering particleOrdering() {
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

    default void forceDrawFamily(LumenProgramFamily family) {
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
