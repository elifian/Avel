package dev.elifian.avel.common.api.example.sky;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelElementRenderer;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.event.AvelDayPhase;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPendingPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;
//#if MC >= 26.3
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//$$ import com.mojang.renderpearl.api.GpuFormat;
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//$$ import com.mojang.renderpearl.api.pipeline.BlendFunction;
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//$$ import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import com.mojang.renderpearl.api.textures.FilterMode;
//$$ import java.util.Optional;
//$$ import net.minecraft.client.renderer.BindGroupLayouts;
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//#else
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuDepthTarget;
//#endif

public final class AvelExampleAurora implements AvelExample, AvelListener, AvelElementRenderer {
    private static final String OWNER = "avel:example_aurora";
    private static final Duration FADE = Duration.ofSeconds(3);
    private static final Duration SKY_TINT_FADE = Duration.ofSeconds(10);
    private static final Vector3fc AURORA_NIGHT_SKY = new Vector3f(0.012f, 0.04f, 0.035f);
    private static final float STAR_BRIGHTNESS_AT_MIDNIGHT = 0.5f;
    private static final long ANIMATION_LOOP_TICKS = 72_000L;
    private static final float TICKS_PER_SECOND = 20.0f;
    private static final Duration PROGRAM_RELEASE_MARGIN = Duration.ofSeconds(1);

    private final Vector3f cameraInNoiseTile = new Vector3f();
    private final Matrix4d inverseModelView = new Matrix4d();
    private final Vector3d eyeFromCamera = new Vector3d();
    private AvelApi api;
    private AuroraRenderer renderer;
    private @Nullable ChaosGpuPendingPipeline marchBuild;
    private @Nullable ChaosGpuPendingPipeline upsampleBuild;
    private ChaosGpuExecutor buildExecutor;
    private boolean isRunning;
    private boolean hasProgramFailed;
    private long releaseProgramAtNanos;

    @Override
    public String id() {
        return "aurora";
    }

    @Override
    public void enable(AvelApi api) {
        this.api = api;
        this.isRunning = true;
        api.registerOwner(OWNER);
        api.registerListener(this);
        AvelOverride aurora = AvelOverride.of(OWNER).fading(FADE, FADE);
        api.elementControl().setRenderer(aurora, AvelSkyElement.STARS, this, false);
        ClientLevel level = Minecraft.getInstance().level;
//#if MC >= 26.3
        //$$ if (level != null && AvelDayPhase.of(level.getOverworldClockTime()) == AvelDayPhase.NIGHT) {
//#else
        if (level != null && AvelDayPhase.of(level.getDayTime()) == AvelDayPhase.NIGHT) {
//#endif
            tintNightSky();
        }
    }

    @Override
    public void disable(AvelApi api) {
        this.isRunning = false;
        this.releaseProgramAtNanos = ChaosClock.nanos() + FADE.plus(PROGRAM_RELEASE_MARGIN).toNanos();
        api.clearOverrides(OWNER);
    }

    @Override
    public void frameBegin(float partialTick) {
        if (this.isRunning || !hasFadeOutFinished()) return;
        if (this.renderer != null) {
            this.renderer.delete();
            this.renderer = null;
        }
        if (this.marchBuild != null) {
            this.marchBuild.cancel();
            this.upsampleBuild.cancel();
            this.marchBuild = null;
            this.upsampleBuild = null;
        }
        this.api.unregisterListener(this);
    }

    @Override
    public void dayPhaseChanged(AvelDayPhase previous, AvelDayPhase current) {
        if (!this.isRunning) return;
        if (current == AvelDayPhase.NIGHT) tintNightSky();
        else if (previous == AvelDayPhase.NIGHT) this.api.sceneControl().clear(OWNER, AvelSceneValue.SKY_COLOR);
    }

    private boolean hasFadeOutFinished() {
        return ChaosClock.nanos() - this.releaseProgramAtNanos >= 0;
    }

    private void tintNightSky() {
        AvelOverride skyTint = AvelOverride.of(OWNER).fading(SKY_TINT_FADE, SKY_TINT_FADE);
        this.api.sceneControl().setVec3(skyTint, AvelSceneValue.SKY_COLOR, AURORA_NIGHT_SKY);
    }

    private float visibility(AvelElementRenderer.Context context) {
        ClientLevel level = Minecraft.getInstance().level;
        boolean isFadingOutBeforeFirstDraw = !this.isRunning && this.renderer == null;
        if (level == null || this.hasProgramFailed || isFadingOutBeforeFirstDraw) return 0.0f;
        float partialTick = context.partialTick();
        float clearSky = 1.0f - level.getRainLevel(partialTick);
        return context.weight() * nightStrength(level, partialTick) * clearSky;
    }

    private static float animationSeconds(AvelElementRenderer.Context context) {
        return (float) (ChaosTicks.client(context.partialTick()) % ANIMATION_LOOP_TICKS / TICKS_PER_SECOND);
    }

    private static float nightStrength(ClientLevel level, float partialTick) {
//#if MC >= 26.3
        //$$ float starBrightness = Minecraft.getInstance().gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.STAR_BRIGHTNESS, partialTick);
//#else
        float starBrightness = level.getStarBrightness(partialTick);
//#endif
        return Math.min(1.0f, starBrightness / STAR_BRIGHTNESS_AT_MIDNIGHT);
    }

    private void placeCameraInNoiseTile(Vec3 cameraPosition, Matrix4fc modelView) {
        Vector3d eye = this.inverseModelView.set(modelView).invert().transformPosition(this.eyeFromCamera.zero());
        this.cameraInNoiseTile.set(wrapIntoNoiseTile(cameraPosition.x + eye.x), (float) (cameraPosition.y + eye.y), wrapIntoNoiseTile(cameraPosition.z + eye.z));
    }

    private static float wrapIntoNoiseTile(double worldCoordinate) {
        double tile = AuroraNoiseTexture.TILE_BLOCKS;
        return (float) (worldCoordinate - Math.floor(worldCoordinate / tile) * tile);
    }

    /** The renderer once its shaders have linked; null while they build, and the sky goes without aurora. */
    private @Nullable AuroraRenderer compiledRenderer() {
        if (this.renderer != null && this.renderer.executor != ChaosGpu.executor()) this.renderer = null;
        if (this.renderer != null) return this.renderer;
        if (this.marchBuild == null) {
            this.buildExecutor = ChaosGpu.executor();
            this.marchBuild = this.buildExecutor.beginPipeline(AuroraRenderer.pipeline(AuroraRenderer.MARCH_LABEL, AuroraRenderer.MARCH_VERTEX_SHADER, AuroraRenderer.MARCH_FRAGMENT_SHADER));
            this.upsampleBuild = this.buildExecutor.beginPipeline(AuroraRenderer.pipeline(AuroraRenderer.UPSAMPLE_LABEL, AuroraRenderer.UPSAMPLE_VERTEX_SHADER, AuroraRenderer.UPSAMPLE_FRAGMENT_SHADER));
        }
        if (!this.marchBuild.isReady() || !this.upsampleBuild.isReady()) return null;
        ChaosGpuPendingPipeline march = this.marchBuild;
        ChaosGpuPendingPipeline upsample = this.upsampleBuild;
        this.marchBuild = null;
        this.upsampleBuild = null;
        try {
            this.renderer = AuroraRenderer.create(this.buildExecutor, march, upsample);
        } catch (RuntimeException exception) {
            this.hasProgramFailed = true;
            throw exception;
        }
        return this.renderer;
    }

    private static final class AuroraRenderer {
        private static final ResourceLocation MARCH_VERTEX_SHADER = Avel.id("shaders/example/aurora.vsh");
        private static final ResourceLocation MARCH_FRAGMENT_SHADER = Avel.id("shaders/example/aurora.fsh");
        private static final ResourceLocation UPSAMPLE_VERTEX_SHADER = Avel.id("shaders/example/aurora_upsample.vsh");
        private static final ResourceLocation UPSAMPLE_FRAGMENT_SHADER = Avel.id("shaders/example/aurora_upsample.fsh");
        private static final double NEAR_PLANE_DEPTH = -1.0;
        private static final double FAR_PLANE_DEPTH = 1.0;
        private static final float NDC_SPAN = 2.0f;
        private static final String MARCH_LABEL = "avel aurora march";
        private static final String UPSAMPLE_LABEL = "avel aurora upsample";
        private static final int NOISE_UNIT = 0;
        private static final int LIGHT_UNIT = 0;
        private static final int SINGLE_LEVEL = 1;
        private static final int NO_TARGETS = 0;

        final ChaosGpuExecutor executor;
        private final ChaosGpuPipeline marchPipeline;
        private final ChaosGpuPipeline upsamplePipeline;
        private final ChaosGpuTexture noiseTexture;
        private final ChaosGpuBindings bindings = new ChaosGpuBindings();
        private final ChaosGpuHostState hostState = new ChaosGpuHostState();
        private final ChaosGpuRenderState state = ChaosGpuRenderState.create()
                .colorWrite(true)
                .depthWrite(false)
                .depthTest(ChaosGpuCompare.ALWAYS)
                .cullMode(ChaosGpuRenderState.CullMode.NONE)
                .noScissor()
                .blend(ChaosGpuBlend.OFF);
//#if MC < 26.3
        private final ChaosGpuRenderState lightState = ChaosGpuRenderState.create().blend(LIGHT_BLEND);
//#endif
        private final Matrix4d inverseViewProjection = new Matrix4d();
        private final Vector3d nearPoint = new Vector3d();
        private final Vector3d centerDirection = new Vector3d();
        private final Vector3d screenXStep = new Vector3d();
        private final Vector3d screenYStep = new Vector3d();
        private final Matrix4f screenToRayDirection = new Matrix4f();
        private ChaosGpuTexture halfResolutionLight;
        private ChaosGpuRenderTarget halfResolutionTarget;
        private int targetWidth = NO_TARGETS;
        private int targetHeight;

        private AuroraRenderer(ChaosGpuExecutor executor, ChaosGpuPipeline marchPipeline, ChaosGpuPipeline upsamplePipeline) {
            this.executor = executor;
            this.marchPipeline = marchPipeline;
            this.upsamplePipeline = upsamplePipeline;
            this.noiseTexture = AuroraNoiseTexture.create(executor);
        }

        /** Takes both linked builds; whatever was taken is closed when the renderer can't be made. */
        static AuroraRenderer create(ChaosGpuExecutor executor, ChaosGpuPendingPipeline march, ChaosGpuPendingPipeline upsample) {
            ChaosGpuPipeline marchPipeline;
            try {
                marchPipeline = march.finish();
            } catch (RuntimeException exception) {
                upsample.cancel();
                throw exception;
            }
            ChaosGpuPipeline upsamplePipeline = null;
            try {
                upsamplePipeline = upsample.finish();
                return new AuroraRenderer(executor, marchPipeline, upsamplePipeline);
            } catch (RuntimeException exception) {
                marchPipeline.close();
                if (upsamplePipeline != null) upsamplePipeline.close();
                throw exception;
            }
        }

        static ChaosGpuPipelineDescriptor pipeline(String label, ResourceLocation vertexShader, ResourceLocation fragmentShader) {
            return ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", AvelShaderResources.load(vertexShader)), ChaosGpuShaderSource.raw(label, AvelShaderResources.load(fragmentShader)));
        }

        private void marchHalfResolution(Matrix4fc projection, Matrix4fc modelView, Vector3fc cameraInNoiseTile, float animationSeconds, float visibility, int width, int height) {
            aimRaysThroughScreen(projection, modelView);
            ensureTargets(width, height);
            float radiansPerPixel = NDC_SPAN / (Math.abs(projection.m11()) * this.halfResolutionLight.height());
            try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(MARCH_LABEL)) {
                pass.setPipeline(this.marchPipeline);
                pass.setRenderTarget(this.halfResolutionTarget);
                pass.setRenderState(this.state.viewport(0, 0, this.halfResolutionLight.width(), this.halfResolutionLight.height()));
                pass.bind(this.bindings.clear().texture2D(NOISE_UNIT, this.noiseTexture));
                pass.uniformMatrix4(this.marchPipeline.uniform("screenToRayDirection"), this.screenToRayDirection);
                pass.uniformInt(this.marchPipeline.uniform("auroraNoise"), NOISE_UNIT);
                pass.uniformFloat(this.marchPipeline.uniform("noiseTileBlocks"), AuroraNoiseTexture.TILE_BLOCKS);
                pass.uniformFloat3(this.marchPipeline.uniform("cameraPosition"), cameraInNoiseTile.x(), cameraInNoiseTile.y(), cameraInNoiseTile.z());
                pass.uniformFloat(this.marchPipeline.uniform("animationSeconds"), animationSeconds);
                pass.uniformFloat(this.marchPipeline.uniform("radiansPerPixel"), radiansPerPixel);
                pass.uniformFloat(this.marchPipeline.uniform("visibility"), visibility);
                pass.drawFullscreen();
            }
        }

        void delete() {
            this.marchPipeline.close();
            this.upsamplePipeline.close();
            this.noiseTexture.close();
            closeTargets();
        }

        private void ensureTargets(int width, int height) {
            if (this.targetWidth == width && this.targetHeight == height) return;
            closeTargets();
            this.halfResolutionLight = this.executor.createTexture2D(MARCH_LABEL, ChaosGpuTextureFormat.RGBA16F, halved(width), halved(height), SINGLE_LEVEL);
            this.executor.setSampler(this.halfResolutionLight, ChaosGpuSampler.LINEAR_CLAMP);
            this.halfResolutionTarget = this.executor.createRenderTarget(MARCH_LABEL, new ChaosGpuTexture[] {this.halfResolutionLight}, null);
//#if MC >= 26.3
            //$$ createSkyLightTarget(width, height);
//#endif
            this.targetWidth = width;
            this.targetHeight = height;
        }

        private void closeTargets() {
            if (this.targetWidth == NO_TARGETS) return;
//#if MC >= 26.3
            //$$ closeSkyLightTarget();
//#endif
            this.halfResolutionTarget.close();
            this.halfResolutionLight.close();
            this.targetWidth = NO_TARGETS;
        }

        private static int halved(int fullSize) {
            return Math.max(1, (fullSize + 1) / 2);
        }

        private void aimRaysThroughScreen(Matrix4fc projection, Matrix4fc modelView) {
            this.inverseViewProjection.set(projection).mul(modelView, this.inverseViewProjection).invert();
            Vector3d center = rayDirectionThrough(0.0, 0.0, this.centerDirection);
            Vector3d right = rayDirectionThrough(1.0, 0.0, this.screenXStep).sub(center);
            Vector3d up = rayDirectionThrough(0.0, 1.0, this.screenYStep).sub(center);
            this.screenToRayDirection.set((float) right.x, (float) right.y, (float) right.z, 0.0f, (float) up.x, (float) up.y, (float) up.z, 0.0f, (float) center.x, (float) center.y, (float) center.z, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f);
        }

        private Vector3d rayDirectionThrough(double screenX, double screenY, Vector3d dest) {
            this.inverseViewProjection.transformProject(screenX, screenY, NEAR_PLANE_DEPTH, this.nearPoint);
            return this.inverseViewProjection.transformProject(screenX, screenY, FAR_PLANE_DEPTH, dest).sub(this.nearPoint);
        }

//#if MC >= 26.3
        //$$ private static final int SCREEN_TRIANGLE_VERTICES = 3;
        //$$ private static final int COLOR_ATTACHMENT = 0;
        //$$ private static final RenderPipeline SKY_LIGHT_PIPELINE = RenderPipeline.builder()
                //$$ .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                //$$ .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
                //$$ .withLocation(Avel.id("pipeline/example_aurora"))
                //$$ .withVertexShader("core/screenquad")
                //$$ .withFragmentShader("core/blit_screen")
                //$$ .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.ADDITIVE), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
                //$$ .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                //$$ .build();
//$$
        //$$ void marchLight(Matrix4fc projection, Matrix4fc modelView, Vector3fc cameraInNoiseTile, float animationSeconds, float visibility, int width, int height) {
            //$$ this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
            //$$ try {
                //$$ marchHalfResolution(projection, modelView, cameraInNoiseTile, animationSeconds, visibility, width, height);
                //$$ this.executor.clearRenderTarget(this.skyLightTarget, COLOR_ATTACHMENT, 0.0f, 0.0f, 0.0f, 0.0f);
                //$$ upsampleToSkyLight(width, height);
            //$$ } finally {
                //$$ this.executor.restoreHostState(this.hostState);
            //$$ }
        //$$ }
//$$
        //$$ private void upsampleToSkyLight(int width, int height) {
            //$$ try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(UPSAMPLE_LABEL)) {
                //$$ pass.setPipeline(this.upsamplePipeline);
                //$$ pass.setRenderTarget(this.skyLightTarget);
                //$$ pass.setRenderState(this.state.viewport(0, 0, width, height));
                //$$ pass.bind(this.bindings.clear().texture2D(LIGHT_UNIT, this.halfResolutionLight));
                //$$ pass.uniformInt(this.upsamplePipeline.uniform("auroraLight"), LIGHT_UNIT);
                //$$ pass.drawFullscreen();
            //$$ }
        //$$ }
//$$
        //$$ void addLightToSky(RenderPass renderPass) {
            //$$ renderPass.setPipeline(RenderSystem.getCompiledPipeline(SKY_LIGHT_PIPELINE));
            //$$ renderPass.setUniform("InSampler", this.executor.hostView(this.skyLight), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            //$$ renderPass.draw(SCREEN_TRIANGLE_VERTICES, 1, 0, 0);
        //$$ }
//$$
        //$$ private ChaosGpuTexture skyLight;
        //$$ private ChaosGpuRenderTarget skyLightTarget;
//$$
        //$$ private void createSkyLightTarget(int width, int height) {
            //$$ this.skyLight = this.executor.createHostTexture2D(UPSAMPLE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height);
            //$$ this.skyLightTarget = this.executor.createRenderTarget(UPSAMPLE_LABEL, new ChaosGpuTexture[] {this.skyLight}, null);
        //$$ }
//$$
        //$$ private void closeSkyLightTarget() {
            //$$ this.skyLightTarget.close();
            //$$ this.skyLight.close();
        //$$ }
//#else
        private static final ChaosGpuBlend LIGHT_BLEND = new ChaosGpuBlend(ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ONE, ChaosGpuBlend.Factor.ZERO, ChaosGpuBlend.Factor.ONE);

        void draw(Matrix4fc projection, Matrix4fc modelView, Vector3fc cameraInNoiseTile, float animationSeconds, float visibility) {
            ChaosGpuDepthTarget hostDepth = this.executor.currentDepthTarget();
            ChaosGpuRenderTarget mainTarget = hostDepth == null ? this.executor.mainRenderTarget() : null;
            int width = hostDepth == null ? mainTarget.width() : hostDepth.width();
            int height = hostDepth == null ? mainTarget.height() : hostDepth.height();
            this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL | ChaosGpuHostState.RENDER_STATE);
            try {
                marchHalfResolution(projection, modelView, cameraInNoiseTile, animationSeconds, visibility, width, height);
                addLightToHostTarget(width, height);
            } finally {
                this.executor.restoreHostState(this.hostState);
            }
        }

        private void addLightToHostTarget(int width, int height) {
            try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(UPSAMPLE_LABEL)) {
                pass.retainRenderTarget();
                pass.setPipeline(this.upsamplePipeline);
                pass.setRenderState(this.lightState.viewport(0, 0, width, height));
                pass.bind(this.bindings.clear().texture2D(LIGHT_UNIT, this.halfResolutionLight));
                pass.uniformInt(this.upsamplePipeline.uniform("auroraLight"), LIGHT_UNIT);
                pass.drawFullscreen();
            }
        }
//#endif

    }

    private static final class AuroraNoiseTexture {
        static final float TILE_BLOCKS = 8192.0f;
        private static final int SIZE = 256;
        private static final int CHANNELS = 4;
        private static final int ACTIVITY_CELLS_ALONG_BAND = 4;
        private static final int ACTIVITY_CELLS_ACROSS_BANDS = 2;
        private static final int ACTIVITY_OCTAVES = 3;
        private static final int RAY_CELLS_ALONG_BAND = 128;
        private static final int RAY_HEIGHT_CELLS_ALONG_BAND = 32;
        private static final int RAY_CELLS_ACROSS_BANDS = 4;
        private static final int ACTIVITY_SEED = 1;
        private static final int SECOND_ACTIVITY_SEED = 2;
        private static final int RAY_SEED = 3;
        private static final int RAY_HEIGHT_SEED = 4;
        private static final int OCTAVE_SEED_STEP = 16;
        private static final float FIRST_OCTAVE_AMPLITUDE = 0.5f;
        private static final float OCTAVE_AMPLITUDE_FALLOFF = 0.5f;
        private static final int HASH_SEED_FACTOR = 0x27D4EB2D;
        private static final int HASH_X_FACTOR = 0x165667B1;
        private static final int HASH_Y_FACTOR = 0x9E3779B1;
        private static final int HASH_SHIFT = 15;
        private static final int HASH_MIX_FACTOR = 0x2C1B3C6D;
        private static final int HASH_FRACTION_BITS = 24;
        private static final float HASH_FRACTION_RANGE = 1 << HASH_FRACTION_BITS;
        private static final float BYTE_MAXIMUM = 255.0f;
        private static final String LABEL = "avel aurora noise";
        private static final int MIP_LEVELS = Integer.numberOfTrailingZeros(SIZE) + 1;

        private AuroraNoiseTexture() {
        }

        static ChaosGpuTexture create(ChaosGpuExecutor executor) {
            ByteBuffer texels = MemoryUtil.memAlloc(SIZE * SIZE * CHANNELS);
            try {
                fillTexels(texels);
                ChaosGpuTexture texture = executor.createTexture2D(LABEL, ChaosGpuTextureFormat.RGBA8, SIZE, SIZE, MIP_LEVELS);
                executor.writeTexture2D(texture, 0, 0, SIZE, SIZE, ChaosGpuTextureFormat.RGBA8, texels);
                executor.generateMipmaps(texture);
                executor.setSampler(texture, ChaosGpuSampler.LINEAR_REPEAT.withMipmap(true));
                return texture;
            } finally {
                MemoryUtil.memFree(texels);
            }
        }

        private static void fillTexels(ByteBuffer texels) {
            for (int row = 0; row < SIZE; row++) {
                for (int column = 0; column < SIZE; column++) {
                    float u = (column + 0.5f) / SIZE;
                    float v = (row + 0.5f) / SIZE;
                    texels.put(toByte(activityNoise(ACTIVITY_SEED, u, v)));
                    texels.put(toByte(activityNoise(SECOND_ACTIVITY_SEED, u, v)));
                    texels.put(toByte(cellNoise(RAY_SEED, u, v, RAY_CELLS_ALONG_BAND, RAY_CELLS_ACROSS_BANDS)));
                    texels.put(toByte(cellNoise(RAY_HEIGHT_SEED, u, v, RAY_HEIGHT_CELLS_ALONG_BAND, RAY_CELLS_ACROSS_BANDS)));
                }
            }
            texels.flip();
        }

        private static float activityNoise(int seed, float u, float v) {
            return layeredNoise(seed, u, v, ACTIVITY_CELLS_ALONG_BAND, ACTIVITY_CELLS_ACROSS_BANDS, ACTIVITY_OCTAVES);
        }

        private static float layeredNoise(int seed, float u, float v, int firstOctaveCellsX, int firstOctaveCellsY, int octaves) {
            float sum = 0.0f;
            float totalAmplitude = 0.0f;
            float amplitude = FIRST_OCTAVE_AMPLITUDE;
            int cellsX = firstOctaveCellsX;
            int cellsY = firstOctaveCellsY;
            for (int octave = 0; octave < octaves; octave++) {
                sum += amplitude * cellNoise(seed + octave * OCTAVE_SEED_STEP, u, v, cellsX, cellsY);
                totalAmplitude += amplitude;
                amplitude *= OCTAVE_AMPLITUDE_FALLOFF;
                cellsX *= 2;
                cellsY *= 2;
            }
            return sum / totalAmplitude;
        }

        private static float cellNoise(int seed, float u, float v, int cellsX, int cellsY) {
            return valueNoise(seed, u * cellsX, v * cellsY, cellsX, cellsY);
        }

        private static float valueNoise(int seed, float x, float y, int cellsX, int cellsY) {
            int left = (int) Math.floor(x);
            int top = (int) Math.floor(y);
            float blendX = smoothBlend(x - left);
            float blendY = smoothBlend(y - top);
            int right = Math.floorMod(left + 1, cellsX);
            int bottom = Math.floorMod(top + 1, cellsY);
            left = Math.floorMod(left, cellsX);
            top = Math.floorMod(top, cellsY);
            float upper = lerp(latticeValue(seed, left, top), latticeValue(seed, right, top), blendX);
            float lower = lerp(latticeValue(seed, left, bottom), latticeValue(seed, right, bottom), blendX);
            return lerp(upper, lower, blendY);
        }

        private static float latticeValue(int seed, int x, int y) {
            int hash = seed * HASH_SEED_FACTOR ^ x * HASH_X_FACTOR ^ y * HASH_Y_FACTOR;
            hash = (hash ^ (hash >>> HASH_SHIFT)) * HASH_MIX_FACTOR;
            hash ^= hash >>> HASH_SHIFT;
            return (hash >>> (Integer.SIZE - HASH_FRACTION_BITS)) / HASH_FRACTION_RANGE;
        }

        private static float smoothBlend(float fraction) {
            return fraction * fraction * (3.0f - 2.0f * fraction);
        }

        private static float lerp(float from, float to, float amount) {
            return from + (to - from) * amount;
        }

        private static byte toByte(float unitValue) {
            return (byte) Math.round(Mth.clamp(unitValue, 0.0f, 1.0f) * BYTE_MAXIMUM);
        }
    }

//#if MC >= 26.3
    //$$ @Override
    //$$ public void prepare(AvelElementRenderer.Context context) {
        //$$ this.hasLightThisFrame = false;
        //$$ float visibility = visibility(context);
        //$$ AuroraRenderer compiled = visibility > 0.0f ? compiledRenderer() : null;
        //$$ if (compiled != null) {
            //$$ placeCameraInNoiseTile(context.camera().getPosition(), context.modelView());
            //$$ compiled.marchLight(context.projection(), context.modelView(), this.cameraInNoiseTile, animationSeconds(context), visibility, context.width(), context.height());
            //$$ this.hasLightThisFrame = true;
        //$$ }
    //$$ }
//$$
    //$$ @Override
    //$$ public void render(AvelElementRenderer.Context context) {
        //$$ if (this.hasLightThisFrame) this.renderer.addLightToSky(context.renderPass());
    //$$ }
//$$
    //$$ private boolean hasLightThisFrame;
//#else
    @Override
    public void render(AvelElementRenderer.Context context) {
        float visibility = visibility(context);
        AuroraRenderer compiled = visibility > 0.0f ? compiledRenderer() : null;
        if (compiled != null) {
            placeCameraInNoiseTile(context.camera().getPosition(), context.modelView());
            compiled.draw(context.projection(), context.modelView(), this.cameraInNoiseTile, animationSeconds(context), visibility);
        }
    }
//#endif
}
