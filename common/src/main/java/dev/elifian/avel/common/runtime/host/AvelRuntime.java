package dev.elifian.avel.common.runtime.host;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import org.jetbrains.annotations.Nullable;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.textures.GpuTextureView;
//$$ import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#else
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
//#endif
//#if MC < 26.3
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

public interface AvelRuntime {
    boolean isActive();

    void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput);

    boolean isRenderingShadow();

    default boolean shouldDrawVanillaEntityShadows() {
        return true;
    }

    boolean shouldDrawClouds();

    boolean shouldDrawSkyObject(SkyObject object);

    boolean shouldDrawOverlay(Overlay overlay);

    /**
     * Writes the terrain draw state of the layer and returns the scene draws its batches begin with, keyed by
     * {@code AvelDrawClass.terrainKey}; null while no pack frame draws world geometry.
     */
    @Nullable AvelSceneDraws terrainDraws(TerrainLayer layer);

    /** The player left the level; the runtime drops what it keeps of it. Render thread. */
    default void leaveLevel() {
    }

    /** The plan lifecycle of the compiled frame graph, or null for a runtime without one. */
    default @Nullable AvelPlanLifecycle plans() {
        return null;
    }

    /** Distance in blocks to the nearest chunk column vanilla has not meshed; infinite without a pack frame. */
    default float nearestUnmeshedColumn() {
        return Float.POSITIVE_INFINITY;
    }

    default boolean isDrawingGbuffers(AvelWorldPhase phase) {
        return false;
    }

    default boolean redirectMainTarget() {
        return false;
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

    default void forceDrawFamily(AvelProgramFamily family) {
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

//#if MC >= 26.3
    //$$ boolean takeOverDraw(AvelHostDraw draw);
//$$
    //$$ boolean takesOverTerrainDraws();
//$$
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
//$$
    //$$ default ChaosGpuTexture translucentDepthTexture() {
        //$$ return null;
    //$$ }
//$$
    //$$ default void copyTranslucentDepth() {
    //$$ }
//#else
    boolean applyVanillaShader(ShaderInstance shader, VertexFormat boundFormat);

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

    default ChaosGpuPipeline bindForeignGeometry(ChaosGpuRenderPass pass, ShaderInstance shader, AvelVertexLayout layout) {
        return null;
    }

    default void releaseChaosGeometry() {
    }

    default boolean beginWeatherMaskOverSkyOverride() {
        return false;
    }

    default void endWeatherMaskOverSkyOverride() {
    }

    default int copyTranslucentDepth() {
        return 0;
    }
//#endif

//#if MC < 26.3
    default boolean interceptVanillaUniform(Uniform uniform) {
        return false;
    }

    default void uploadInterceptedUniforms(VertexBuffer drawnStaticBuffer) {
    }

    int NO_SCENE_DEPTH = 0;

    default int sceneDepthTexture() {
        return NO_SCENE_DEPTH;
    }

    default void fitScreenSizeToTargets(ShaderInstance shader) {
    }
//#endif
}
