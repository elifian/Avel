package dev.elifian.avel.common.world;

//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//$$ import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#else
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
//#endif
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
//#if MC < 26.3
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
//#endif
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
//#if MC < 26.3
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

public interface AvelRuntime {
    boolean isActive();

    void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput);

//#if MC >= 26.3
    //$$ boolean takeOverDraw(AvelHostDraw draw);
//$$
    //$$ boolean takesOverTerrainDraws();
//#else
    boolean applyVanillaShader(ShaderInstance shader);

    default void jitterKeptVanillaShader(ShaderInstance shader) {
    }

    void releaseVanillaShader();

    default boolean vanillaShaderMatches(VertexFormat format) {
        return true;
    }

    default ChaosGpuPipeline bindRetainedGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return null;
    }

    default ChaosGpuPipeline bindEffectGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, List<AvelShaderInjection> injections) {
        return null;
    }

    default void releaseChaosGeometry() {
    }
//#endif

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

//#if MC < 26.3
    default boolean interceptVanillaUniform(Uniform uniform) {
        return false;
    }

    default void uploadInterceptedUniforms(VertexBuffer drawnStaticBuffer) {
    }
//#endif

    default boolean redirectMainTarget() {
        return false;
    }

//#if MC < 26.3
    default int sceneDepthTexture() {
        return AvelShaderHooks.NO_SCENE_DEPTH;
    }

    default void fitScreenSizeToTargets(ShaderInstance shader) {
    }
//#endif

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

//#if MC >= 26.3
    //$$ default GpuTextureView routeVanillaSkyPass(int width, int height) {
        //$$ return null;
    //$$ }
//$$
    //$$ default void endVanillaSkyPass() {
    //$$ }
//$$
    //$$ default boolean masksSkyAlpha() {
        //$$ return false;
    //$$ }
//$$
    //$$ default GpuTextureView weatherMaskTarget() {
        //$$ return null;
    //$$ }
//#else
    default boolean beginWeatherMaskOverSkyOverride() {
        return false;
    }

    default void endWeatherMaskOverSkyOverride() {
    }
//#endif

    default void forceDrawFamily(AvelProgramFamily family) {
    }

//#if MC >= 26.3
    //$$ default ChaosGpuTexture translucentDepthTexture() {
        //$$ return null;
    //$$ }
//$$
    //$$ default void copyTranslucentDepth() {
    //$$ }
//#else
    default int copyTranslucentDepth() {
        return 0;
    }
//#endif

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
