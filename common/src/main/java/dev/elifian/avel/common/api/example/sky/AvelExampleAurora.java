package dev.elifian.avel.common.api.example.sky;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.control.AvelElementRenderer;
import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.event.AvelDayPhase;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.example.AvelExample;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.chaoslib.common.api.tick.ChaosTicks;
import java.nio.ByteBuffer;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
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
//$$ import dev.elifian.avel.common.world.AvelFrameInput;
//$$ import dev.elifian.avel.common.world.hook.AvelFrameHooks;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
//$$ import java.util.Optional;
//$$ import net.minecraft.client.renderer.BindGroupLayouts;
//$$ import net.minecraft.world.attribute.EnvironmentAttributes;
//#else
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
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
    private boolean isRunning;
    private boolean hasProgramFailed;
    private long releaseProgramAtNanos;
//#if MC >= 26.3
    //$$ private boolean hasLightThisFrame;
//#endif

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
        this.releaseProgramAtNanos = System.nanoTime() + FADE.plus(PROGRAM_RELEASE_MARGIN).toNanos();
        api.clearOverrides(OWNER);
    }

    @Override
    public void frameBegin(float partialTick) {
        if (this.isRunning || !hasFadeOutFinished()) {
            return;
        }
        if (this.renderer != null) {
            this.renderer.delete();
            this.renderer = null;
        }
        this.api.unregisterListener(this);
    }

    @Override
    public void dayPhaseChanged(AvelDayPhase previous, AvelDayPhase current) {
        if (!this.isRunning) {
            return;
        }
        if (current == AvelDayPhase.NIGHT) {
            tintNightSky();
        } else if (previous == AvelDayPhase.NIGHT) {
            this.api.sceneControl().clear(OWNER, AvelSceneValue.SKY_COLOR);
        }
    }

    private boolean hasFadeOutFinished() {
        return System.nanoTime() - this.releaseProgramAtNanos >= 0;
    }

    private void tintNightSky() {
        AvelOverride skyTint = AvelOverride.of(OWNER).fading(SKY_TINT_FADE, SKY_TINT_FADE);
        this.api.sceneControl().setVec3(skyTint, AvelSceneValue.SKY_COLOR, AURORA_NIGHT_SKY);
    }

//#if MC >= 26.3
    //$$ @Override
    //$$ public void prepare(AvelElementRenderer.Context context) {
        //$$ this.hasLightThisFrame = false;
        //$$ float visibility = visibility(context);
        //$$ if (visibility > 0.0f) {
            //$$ placeCameraInNoiseTile(context.camera().getPosition(), context.modelView());
            //$$ AvelFrameInput frame = AvelFrameHooks.frameInput();
            //$$ compiledRenderer().marchLight(context.projection(), context.modelView(), this.cameraInNoiseTile, animationSeconds(context), visibility, frame.width, frame.height);
            //$$ this.hasLightThisFrame = true;
        //$$ }
    //$$ }
//$$
    //$$ @Override
    //$$ public void render(AvelElementRenderer.Context context) {
        //$$ if (this.hasLightThisFrame) this.renderer.addLightToSky(context.renderPass());
    //$$ }
//#else
    @Override
    public void render(AvelElementRenderer.Context context) {
        float visibility = visibility(context);
        if (visibility > 0.0f) {
            placeCameraInNoiseTile(context.camera().getPosition(), context.modelView());
            compiledRenderer().draw(context.projection(), context.modelView(), this.cameraInNoiseTile, animationSeconds(context), visibility);
        }
    }
//#endif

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

    private AuroraRenderer compiledRenderer() {
//#if MC >= 26.3
        //$$ if (this.renderer != null && this.renderer.executor != ChaosGpu.executor()) this.renderer = null;
//#endif
        if (this.renderer == null) {
            try {
                this.renderer = AuroraRenderer.create();
            } catch (RuntimeException exception) {
                this.hasProgramFailed = true;
                throw exception;
            }
        }
        return this.renderer;
    }

    private static final class AuroraRenderer {
        private static final ResourceLocation MARCH_VERTEX_SHADER = Avel.id("shaders/example/aurora.vsh");
        private static final ResourceLocation MARCH_FRAGMENT_SHADER = Avel.id("shaders/example/aurora.fsh");
        private static final ResourceLocation UPSAMPLE_VERTEX_SHADER = Avel.id("shaders/example/aurora_upsample.vsh");
        private static final ResourceLocation UPSAMPLE_FRAGMENT_SHADER = Avel.id("shaders/example/aurora_upsample.fsh");
        private static final int SCREEN_TRIANGLE_VERTICES = 3;
        private static final double NEAR_PLANE_DEPTH = -1.0;
        private static final double FAR_PLANE_DEPTH = 1.0;
        private static final float NDC_SPAN = 2.0f;
//#if MC >= 26.3
        //$$ private static final String MARCH_LABEL = "avel aurora march";
        //$$ private static final String UPSAMPLE_LABEL = "avel aurora upsample";
        //$$ private static final int NOISE_UNIT = 0;
        //$$ private static final int LIGHT_UNIT = 0;
        //$$ private static final int COLOR_ATTACHMENT = 0;
        //$$ private static final int SINGLE_LEVEL = 1;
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
        //$$ final ChaosGpuExecutor executor;
        //$$ private final ChaosGpuPipeline marchPipeline;
        //$$ private final ChaosGpuPipeline upsamplePipeline;
        //$$ private final ChaosGpuTexture noiseTexture;
        //$$ private final ChaosGpuBindings bindings = new ChaosGpuBindings();
        //$$ private final ChaosGpuHostState hostState = new ChaosGpuHostState();
        //$$ private final ChaosGpuRenderState state = ChaosGpuRenderState.create()
                //$$ .colorWrite(true)
                //$$ .depthTest(ChaosGpuCompare.ALWAYS)
                //$$ .cullMode(ChaosGpuRenderState.CullMode.NONE)
                //$$ .noScissor()
                //$$ .blend(ChaosGpuBlend.OFF);
        //$$ private ChaosGpuTexture halfResolutionLight;
        //$$ private ChaosGpuRenderTarget halfResolutionTarget;
        //$$ private ChaosGpuTexture skyLight;
        //$$ private ChaosGpuRenderTarget skyLightTarget;
//#else
        private static final int AURORA_TEXTURE_UNIT = 0;
        private static final int MATRIX4_VALUES = 16;

        private final int marchProgramId;
        private final int upsampleProgramId;
        private final int emptyVertexArrayId;
        private final int noiseTextureId;
        private final int screenToRayDirectionLocation;
        private final int noiseSamplerLocation;
        private final int noiseTileBlocksLocation;
        private final int cameraPositionLocation;
        private final int animationSecondsLocation;
        private final int radiansPerPixelLocation;
        private final int visibilityLocation;
        private final int lightSamplerLocation;
        private final float[] screenToRayDirectionValues = new float[MATRIX4_VALUES];
        private final HalfResolutionLight halfResolutionLight = new HalfResolutionLight();
        private final SavedGlState savedState = new SavedGlState();
//#endif
        private final Matrix4d inverseViewProjection = new Matrix4d();
        private final Vector3d nearPoint = new Vector3d();
        private final Vector3d centerDirection = new Vector3d();
        private final Vector3d screenXStep = new Vector3d();
        private final Vector3d screenYStep = new Vector3d();
        private final Matrix4f screenToRayDirection = new Matrix4f();

//#if MC >= 26.3
        //$$ private AuroraRenderer(ChaosGpuExecutor executor, ChaosGpuPipeline marchPipeline, ChaosGpuPipeline upsamplePipeline) {
            //$$ this.executor = executor;
            //$$ this.marchPipeline = marchPipeline;
            //$$ this.upsamplePipeline = upsamplePipeline;
            //$$ this.noiseTexture = AuroraNoiseTexture.create(executor);
        //$$ }
//$$
        //$$ static AuroraRenderer create() {
            //$$ ChaosGpuExecutor executor = ChaosGpu.executor();
            //$$ ChaosGpuPipeline marchPipeline = compile(executor, MARCH_LABEL, MARCH_VERTEX_SHADER, MARCH_FRAGMENT_SHADER);
            //$$ try {
                //$$ return new AuroraRenderer(executor, marchPipeline, compile(executor, UPSAMPLE_LABEL, UPSAMPLE_VERTEX_SHADER, UPSAMPLE_FRAGMENT_SHADER));
            //$$ } catch (RuntimeException exception) {
                //$$ marchPipeline.close();
                //$$ throw exception;
            //$$ }
        //$$ }
//$$
        //$$ private static ChaosGpuPipeline compile(ChaosGpuExecutor executor, String label, ResourceLocation vertexShader, ResourceLocation fragmentShader) {
            //$$ return executor.createPipeline(ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", AvelShaderResources.load(vertexShader)), ChaosGpuShaderSource.raw(label, AvelShaderResources.load(fragmentShader))));
        //$$ }
//$$
        //$$ void marchLight(Matrix4fc projection, Matrix4fc modelView, Vector3fc cameraInNoiseTile, float animationSeconds, float visibility, int width, int height) {
            //$$ aimRaysThroughScreen(projection, modelView);
            //$$ ensureTargets(width, height);
            //$$ float radiansPerPixel = NDC_SPAN / (Math.abs(projection.m11()) * this.halfResolutionLight.height());
            //$$ this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
            //$$ try {
                //$$ try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(MARCH_LABEL)) {
                    //$$ pass.setPipeline(this.marchPipeline);
                    //$$ pass.setRenderTarget(this.halfResolutionTarget);
                    //$$ pass.setRenderState(this.state.viewport(0, 0, this.halfResolutionLight.width(), this.halfResolutionLight.height()));
                    //$$ pass.bind(this.bindings.clear().texture2D(NOISE_UNIT, this.noiseTexture));
                    //$$ pass.uniformMatrix4(this.marchPipeline.uniform("screenToRayDirection"), this.screenToRayDirection);
                    //$$ pass.uniformInt(this.marchPipeline.uniform("auroraNoise"), NOISE_UNIT);
                    //$$ pass.uniformFloat(this.marchPipeline.uniform("noiseTileBlocks"), AuroraNoiseTexture.TILE_BLOCKS);
                    //$$ pass.uniformFloat3(this.marchPipeline.uniform("cameraPosition"), cameraInNoiseTile.x(), cameraInNoiseTile.y(), cameraInNoiseTile.z());
                    //$$ pass.uniformFloat(this.marchPipeline.uniform("animationSeconds"), animationSeconds);
                    //$$ pass.uniformFloat(this.marchPipeline.uniform("radiansPerPixel"), radiansPerPixel);
                    //$$ pass.uniformFloat(this.marchPipeline.uniform("visibility"), visibility);
                    //$$ pass.drawFullscreen();
                //$$ }
                //$$ this.executor.clearRenderTarget(this.skyLightTarget, COLOR_ATTACHMENT, 0.0f, 0.0f, 0.0f, 0.0f);
                //$$ try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(UPSAMPLE_LABEL)) {
                    //$$ pass.setPipeline(this.upsamplePipeline);
                    //$$ pass.setRenderTarget(this.skyLightTarget);
                    //$$ pass.setRenderState(this.state.viewport(0, 0, width, height));
                    //$$ pass.bind(this.bindings.clear().texture2D(LIGHT_UNIT, this.halfResolutionLight));
                    //$$ pass.uniformInt(this.upsamplePipeline.uniform("auroraLight"), LIGHT_UNIT);
                    //$$ pass.drawFullscreen();
                //$$ }
            //$$ } finally {
                //$$ this.executor.restoreHostState(this.hostState);
            //$$ }
        //$$ }
//$$
        //$$ void addLightToSky(RenderPass renderPass) {
            //$$ renderPass.setPipeline(RenderSystem.getCompiledPipeline(SKY_LIGHT_PIPELINE));
            //$$ renderPass.setUniform("InSampler", this.executor.hostView(this.skyLight), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            //$$ renderPass.draw(SCREEN_TRIANGLE_VERTICES, 1, 0, 0);
        //$$ }
//$$
        //$$ void delete() {
            //$$ this.marchPipeline.close();
            //$$ this.upsamplePipeline.close();
            //$$ this.noiseTexture.close();
            //$$ closeTargets();
        //$$ }
//$$
        //$$ private void ensureTargets(int width, int height) {
            //$$ if (this.skyLight != null && this.skyLight.width() == width && this.skyLight.height() == height) {
                //$$ return;
            //$$ }
            //$$ closeTargets();
            //$$ this.halfResolutionLight = this.executor.createTexture2D(MARCH_LABEL, ChaosGpuTextureFormat.RGBA16F, halved(width), halved(height), SINGLE_LEVEL);
            //$$ this.executor.setSampler(this.halfResolutionLight, ChaosGpuSampler.LINEAR_CLAMP);
            //$$ this.halfResolutionTarget = this.executor.createRenderTarget(MARCH_LABEL, new ChaosGpuTexture[] {this.halfResolutionLight}, null);
            //$$ this.skyLight = this.executor.createHostTexture2D(UPSAMPLE_LABEL, ChaosGpuTextureFormat.RGBA8, width, height);
            //$$ this.skyLightTarget = this.executor.createRenderTarget(UPSAMPLE_LABEL, new ChaosGpuTexture[] {this.skyLight}, null);
        //$$ }
//$$
        //$$ private void closeTargets() {
            //$$ if (this.skyLight != null) {
                //$$ this.skyLightTarget.close();
                //$$ this.skyLight.close();
                //$$ this.halfResolutionTarget.close();
                //$$ this.halfResolutionLight.close();
            //$$ }
        //$$ }
//$$
        //$$ private static int halved(int fullSize) {
            //$$ return Math.max(1, (fullSize + 1) / 2);
        //$$ }
//#else
        private AuroraRenderer(int marchProgramId, int upsampleProgramId) {
            this.marchProgramId = marchProgramId;
            this.upsampleProgramId = upsampleProgramId;
            this.emptyVertexArrayId = GL30.glGenVertexArrays();
            this.noiseTextureId = AuroraNoiseTexture.create();
            this.screenToRayDirectionLocation = GL20.glGetUniformLocation(marchProgramId, "screenToRayDirection");
            this.noiseSamplerLocation = GL20.glGetUniformLocation(marchProgramId, "auroraNoise");
            this.noiseTileBlocksLocation = GL20.glGetUniformLocation(marchProgramId, "noiseTileBlocks");
            this.cameraPositionLocation = GL20.glGetUniformLocation(marchProgramId, "cameraPosition");
            this.animationSecondsLocation = GL20.glGetUniformLocation(marchProgramId, "animationSeconds");
            this.radiansPerPixelLocation = GL20.glGetUniformLocation(marchProgramId, "radiansPerPixel");
            this.visibilityLocation = GL20.glGetUniformLocation(marchProgramId, "visibility");
            this.lightSamplerLocation = GL20.glGetUniformLocation(upsampleProgramId, "auroraLight");
        }

        static AuroraRenderer create() {
            int marchProgramId = linkProgram(MARCH_VERTEX_SHADER, MARCH_FRAGMENT_SHADER);
            try {
                return new AuroraRenderer(marchProgramId, linkProgram(UPSAMPLE_VERTEX_SHADER, UPSAMPLE_FRAGMENT_SHADER));
            } catch (IllegalStateException exception) {
                GL20.glDeleteProgram(marchProgramId);
                throw exception;
            }
        }

        private static int linkProgram(ResourceLocation vertexShader, ResourceLocation fragmentShader) {
            int programId = GL20.glCreateProgram();
            String compileLogs = attachShader(programId, GL20.GL_VERTEX_SHADER, vertexShader) + attachShader(programId, GL20.GL_FRAGMENT_SHADER, fragmentShader);
            GL20.glLinkProgram(programId);
            if (GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                String linkLog = GL20.glGetProgramInfoLog(programId);
                GL20.glDeleteProgram(programId);
                throw new IllegalStateException("aurora shaders failed to build: " + compileLogs + linkLog);
            }
            return programId;
        }

        private static String attachShader(int programId, int stage, ResourceLocation file) {
            int shaderId = GL20.glCreateShader(stage);
            GL20.glShaderSource(shaderId, AvelShaderResources.load(file));
            GL20.glCompileShader(shaderId);
            String compileLog = GL20.glGetShaderInfoLog(shaderId);
            GL20.glAttachShader(programId, shaderId);
            GL20.glDeleteShader(shaderId);
            return compileLog;
        }

        void draw(Matrix4fc projection, Matrix4fc modelView, Vector3fc cameraInNoiseTile, float animationSeconds, float visibility) {
            aimRaysThroughScreen(projection, modelView);
            this.savedState.capture(AURORA_TEXTURE_UNIT);
            setFullScreenDrawState();
            GL30.glBindVertexArray(this.emptyVertexArrayId);
            marchCurtainsAtHalfResolution(projection, cameraInNoiseTile, animationSeconds, visibility);
            addLightToSky();
            this.savedState.restore();
        }

        void delete() {
            GL20.glDeleteProgram(this.marchProgramId);
            GL20.glDeleteProgram(this.upsampleProgramId);
            GL30.glDeleteVertexArrays(this.emptyVertexArrayId);
            GL11.glDeleteTextures(this.noiseTextureId);
            this.halfResolutionLight.delete();
        }

        private void marchCurtainsAtHalfResolution(Matrix4fc projection, Vector3fc cameraInNoiseTile, float animationSeconds, float visibility) {
            this.halfResolutionLight.bindForDrawing(this.savedState.viewportWidth(), this.savedState.viewportHeight());
            float radiansPerPixel = NDC_SPAN / (Math.abs(projection.m11()) * this.halfResolutionLight.height());
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.noiseTextureId);
            GL20.glUseProgram(this.marchProgramId);
            GL20.glUniformMatrix4fv(this.screenToRayDirectionLocation, false, this.screenToRayDirection.get(this.screenToRayDirectionValues));
            GL20.glUniform1i(this.noiseSamplerLocation, AURORA_TEXTURE_UNIT);
            GL20.glUniform1f(this.noiseTileBlocksLocation, AuroraNoiseTexture.TILE_BLOCKS);
            GL20.glUniform3f(this.cameraPositionLocation, cameraInNoiseTile.x(), cameraInNoiseTile.y(), cameraInNoiseTile.z());
            GL20.glUniform1f(this.animationSecondsLocation, animationSeconds);
            GL20.glUniform1f(this.radiansPerPixelLocation, radiansPerPixel);
            GL20.glUniform1f(this.visibilityLocation, visibility);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, SCREEN_TRIANGLE_VERTICES);
        }

        private void addLightToSky() {
            this.savedState.bindCapturedTarget();
            GL11.glEnable(GL11.GL_BLEND);
            GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.halfResolutionLight.textureId());
            GL20.glUseProgram(this.upsampleProgramId);
            GL20.glUniform1i(this.lightSamplerLocation, AURORA_TEXTURE_UNIT);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, SCREEN_TRIANGLE_VERTICES);
        }

        private static void setFullScreenDrawState() {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
//#endif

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
    }

//#if MC < 26.3
    private static final class HalfResolutionLight {
        private static final int NONE = 0;
        private static final int SMALLEST_SIZE = 1;

        private int framebufferId;
        private int textureId;
        private int width;
        private int height;

        int textureId() {
            return this.textureId;
        }

        int height() {
            return this.height;
        }

        void bindForDrawing(int fullWidth, int fullHeight) {
            if (this.framebufferId == NONE) {
                this.framebufferId = GL30.glGenFramebuffers();
                this.textureId = GL11.glGenTextures();
            }
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.framebufferId);
            int halfWidth = halved(fullWidth);
            int halfHeight = halved(fullHeight);
            if (halfWidth != this.width || halfHeight != this.height) {
                allocate(halfWidth, halfHeight);
            }
            GL11.glViewport(0, 0, halfWidth, halfHeight);
        }

        void delete() {
            if (this.framebufferId != NONE) {
                GL30.glDeleteFramebuffers(this.framebufferId);
                GL11.glDeleteTextures(this.textureId);
            }
        }

        private static int halved(int fullSize) {
            return Math.max(SMALLEST_SIZE, (fullSize + 1) / 2);
        }

        private void allocate(int halfWidth, int halfHeight) {
            int previousUnpackBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, NONE);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.textureId);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, halfWidth, halfHeight, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, this.textureId, 0);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, previousUnpackBuffer);
            this.width = halfWidth;
            this.height = halfHeight;
        }
    }
//#endif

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
//#if MC >= 26.3
        //$$ private static final String LABEL = "avel aurora noise";
        //$$ private static final int MIP_LEVELS = Integer.numberOfTrailingZeros(SIZE) + 1;
//#else
        private static final int NO_BUFFER = 0;
//#endif

        private AuroraNoiseTexture() {
        }

//#if MC >= 26.3
        //$$ static ChaosGpuTexture create(ChaosGpuExecutor executor) {
            //$$ ByteBuffer texels = MemoryUtil.memAlloc(SIZE * SIZE * CHANNELS);
            //$$ try {
                //$$ fillTexels(texels);
                //$$ ChaosGpuTexture texture = executor.createTexture2D(LABEL, ChaosGpuTextureFormat.RGBA8, SIZE, SIZE, MIP_LEVELS);
                //$$ executor.writeTexture2D(texture, 0, 0, SIZE, SIZE, ChaosGpuTextureFormat.RGBA8, texels);
                //$$ executor.generateMipmaps(texture);
                //$$ executor.setSampler(texture, ChaosGpuSampler.LINEAR_REPEAT.withMipmap(true));
                //$$ return texture;
            //$$ } finally {
                //$$ MemoryUtil.memFree(texels);
            //$$ }
        //$$ }
//#else
        static int create() {
            ByteBuffer texels = MemoryUtil.memAlloc(SIZE * SIZE * CHANNELS);
            try {
                fillTexels(texels);
                return upload(texels);
            } finally {
                MemoryUtil.memFree(texels);
            }
        }
//#endif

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
            return (byte) Math.round(Math.max(0.0f, Math.min(1.0f, unitValue)) * BYTE_MAXIMUM);
        }

        private static int upload(ByteBuffer texels) {
            int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int previousUnpackBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            UnpackLayout previousUnpackLayout = UnpackLayout.current();
            UnpackLayout.TIGHTLY_PACKED.apply();
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, NO_BUFFER);
            int textureId = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SIZE, SIZE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, texels);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, previousUnpackBuffer);
            previousUnpackLayout.apply();
            return textureId;
        }

        private record UnpackLayout(int rowLength, int skipRows, int skipPixels, int alignment) {
            private static final int RGBA_ROW_ALIGNMENT = 4;
            static final UnpackLayout TIGHTLY_PACKED = new UnpackLayout(0, 0, 0, RGBA_ROW_ALIGNMENT);

            static UnpackLayout current() {
                return new UnpackLayout(GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH),
                        GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS),
                        GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT));
            }

            void apply() {
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, this.rowLength);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, this.skipRows);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, this.skipPixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, this.alignment);
            }
        }
//#endif
    }

//#if MC < 26.3
    private static final class SavedGlState {
        private static final int VIEWPORT_VALUES = 4;
        private static final int VIEWPORT_X = 0;
        private static final int VIEWPORT_Y = 1;
        private static final int VIEWPORT_WIDTH = 2;
        private static final int VIEWPORT_HEIGHT = 3;

        private final int[] viewport = new int[VIEWPORT_VALUES];
        private int programId;
        private int vertexArrayId;
        private int drawFramebufferId;
        private int readFramebufferId;
        private int activeTextureUnit;
        private int textureOnAuroraUnit;
        private boolean isBlendEnabled;
        private int blendEquationRgb;
        private int blendEquationAlpha;
        private int blendSourceRgb;
        private int blendDestinationRgb;
        private int blendSourceAlpha;
        private int blendDestinationAlpha;
        private boolean isDepthTestEnabled;
        private boolean isDepthWriteEnabled;
        private boolean isCullFaceEnabled;
        private boolean isScissorTestEnabled;

        int viewportWidth() {
            return this.viewport[VIEWPORT_WIDTH];
        }

        int viewportHeight() {
            return this.viewport[VIEWPORT_HEIGHT];
        }

        void bindCapturedTarget() {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.drawFramebufferId);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.readFramebufferId);
            GL11.glViewport(this.viewport[VIEWPORT_X], this.viewport[VIEWPORT_Y], this.viewport[VIEWPORT_WIDTH], this.viewport[VIEWPORT_HEIGHT]);
        }

        void capture(int auroraTextureUnit) {
            this.programId = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            this.vertexArrayId = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            this.drawFramebufferId = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            this.readFramebufferId = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, this.viewport);
            this.isScissorTestEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
            this.isBlendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
            this.blendEquationRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
            this.blendEquationAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
            this.blendSourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            this.blendDestinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            this.blendSourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            this.blendDestinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            this.isDepthTestEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            this.isDepthWriteEnabled = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            this.isCullFaceEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            this.activeTextureUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + auroraTextureUnit);
            this.textureOnAuroraUnit = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }

        void restore() {
            bindCapturedTarget();
            GL20.glUseProgram(this.programId);
            GL30.glBindVertexArray(this.vertexArrayId);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.textureOnAuroraUnit);
            GL13.glActiveTexture(this.activeTextureUnit);
            setCapability(GL11.GL_BLEND, this.isBlendEnabled);
            GL20.glBlendEquationSeparate(this.blendEquationRgb, this.blendEquationAlpha);
            GL14.glBlendFuncSeparate(this.blendSourceRgb, this.blendDestinationRgb, this.blendSourceAlpha, this.blendDestinationAlpha);
            setCapability(GL11.GL_DEPTH_TEST, this.isDepthTestEnabled);
            GL11.glDepthMask(this.isDepthWriteEnabled);
            setCapability(GL11.GL_CULL_FACE, this.isCullFaceEnabled);
            setCapability(GL11.GL_SCISSOR_TEST, this.isScissorTestEnabled);
        }

        private static void setCapability(int capability, boolean isEnabled) {
            if (isEnabled) {
                GL11.glEnable(capability);
            } else {
                GL11.glDisable(capability);
            }
        }
    }
}
