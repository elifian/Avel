package dev.elifian.chaoslumen.common.api.example.sky;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.control.LumenElementRenderer;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;
import dev.elifian.chaoslumen.common.api.control.LumenSceneValue;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.event.LumenDayPhase;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.example.LumenExample;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import java.nio.ByteBuffer;
import java.time.Duration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * Example {@code aurora}: a few thin aurora curtains hanging in the night sky, bright green at their lower edge and
 * fading to violet-red towards the top, streaked by vertical rays. The curtains live in the world: four bands per
 * 8192 blocks run east to west between {@code y = 240} and {@code y = 900}. They stay in place when the camera turns
 * and slide past with parallax when it moves; walking under a band shows it overhead. They are never still: the
 * bands bend slowly, folds grow, calm down and travel along them, counter-folds run the other way, small curls ripple
 * through unsettled stretches, and now and then a slowly wandering vortex twists the bands into a spiral. Rays sway
 * and flicker on their own and change height, bright patches pulse, waves and pulses of brightness run along the
 * curtains, and a few times an hour a slow substorm-like surge brightens and widens the curtains, lifts their rays,
 * reddens their tops and adds a pink lower fringe.
 * A {@link LumenElementRenderer} takes over the {@link LumenSkyElement#STARS} layer and draws with its own small GL
 * programs ({@code shaders/example/aurora.vsh}/{@code .fsh} and {@code aurora_upsample.vsh}/{@code .fsh}). The view
 * rays come from the inverse of the frame's {@link LumenElementRenderer.Context#projection() projection} times
 * {@link LumenElementRenderer.Context#modelView() model-view}, the matrices the world and sky are drawn with, view
 * bobbing included, so the curtains stay glued to the sky while the view bobs. The inverse is taken in double
 * precision on the CPU and turned into a small matrix that maps a screen position to its ray direction: unprojecting
 * to the far plane through a float inverse on the GPU loses most of its precision and shook the aurora by several
 * pixels while the bobbing died down. The rays start at the eye, the camera's world position plus the bobbing
 * offset, wrapped into one noise tile in double precision. Each curtain is a vertical sheet with no thickness, its
 * shape a sum of drifting waves computed in the shader: the fragment shader walks the ray's stretch inside the
 * curtain layer in 24 steps only to find where it crosses a band, then places the crossing exactly, so the sheets
 * have no step or dither pattern; folds too tight for the steps to follow fade out instead of breaking into teeth.
 * At the crossing a small tiling noise texture made once on the first visible frame gives which parts of the band
 * glow, the ray streaks and their heights and the brightness pulses, read with a mip level that matches the pixel's
 * footprint on the curtain. Curtains seen edge-on glow brighter, like real ones, and fade out softly where the view
 * grazes a fold; light fades with distance and near the horizon. Rays below the horizon or missing the
 * layer end before any step, and nothing is drawn by day, in rain or once {@link LumenElementRenderer.Context#weight()}
 * reaches 0. The search runs at half the target's resolution into an off-screen texture; a second program stretches
 * it over the target with a small four-tap blur and adds the colour (blend {@code ONE, ONE}) without touching the
 * target's alpha, so in the sky override buffer the aurora adds light over the pack's sky instead of hiding it. Every
 * GL state the draw changes is restored afterwards. The programs and textures are kept through the fade-out after
 * {@link #disable}; a {@link LumenListener#frameBegin frame listener} deletes them once the fade-out is over, and
 * enabling the example again before that reuses them. A {@link LumenListener#dayPhaseChanged day phase listener}
 * gives the night sky a faint green glow with a slow fading override and clears it when the night ends.
 */
public final class LumenExampleAurora implements LumenExample, LumenListener {
    private static final String OWNER = "chaoslumen:example_aurora";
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
    private LumenApi api;
    private AuroraRenderer renderer;
    private boolean isRunning;
    private boolean hasProgramFailed;
    private long releaseProgramAtNanos;

    @Override
    public String id() {
        return "aurora";
    }

    @Override
    public void enable(LumenApi api) {
        this.api = api;
        this.isRunning = true;
        api.registerOwner(OWNER);
        api.registerListener(this);
        LumenOverride aurora = LumenOverride.of(OWNER).fading(FADE, FADE);
        api.elementControl().setRenderer(aurora, LumenSkyElement.STARS, this::drawAurora, false);
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && LumenDayPhase.of(level.getDayTime()) == LumenDayPhase.NIGHT) {
            tintNightSky();
        }
    }

    @Override
    public void disable(LumenApi api) {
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
    public void dayPhaseChanged(LumenDayPhase previous, LumenDayPhase current) {
        if (!this.isRunning) {
            return;
        }
        if (current == LumenDayPhase.NIGHT) {
            tintNightSky();
        } else if (previous == LumenDayPhase.NIGHT) {
            this.api.sceneControl().clear(OWNER, LumenSceneValue.SKY_COLOR);
        }
    }

    private boolean hasFadeOutFinished() {
        return System.nanoTime() - this.releaseProgramAtNanos >= 0;
    }

    private void tintNightSky() {
        LumenOverride skyTint = LumenOverride.of(OWNER).fading(SKY_TINT_FADE, SKY_TINT_FADE);
        this.api.sceneControl().setVec3(skyTint, LumenSceneValue.SKY_COLOR, AURORA_NIGHT_SKY);
    }

    private void drawAurora(LumenElementRenderer.Context context) {
        ClientLevel level = Minecraft.getInstance().level;
        boolean isFadingOutBeforeFirstDraw = !this.isRunning && this.renderer == null;
        if (level == null || this.hasProgramFailed || isFadingOutBeforeFirstDraw) {
            return;
        }
        float partialTick = context.partialTick();
        float clearSky = 1.0f - level.getRainLevel(partialTick);
        float visibility = context.weight() * nightStrength(level, partialTick) * clearSky;
        if (visibility <= 0.0f) {
            return;
        }
        float animationSeconds = (level.getGameTime() % ANIMATION_LOOP_TICKS + partialTick) / TICKS_PER_SECOND;
        placeCameraInNoiseTile(context.camera().getPosition(), context.modelView());
        compiledRenderer().draw(context.projection(), context.modelView(), this.cameraInNoiseTile, animationSeconds,
                visibility);
    }

    private static float nightStrength(ClientLevel level, float partialTick) {
        return Math.min(1.0f, level.getStarBrightness(partialTick) / STAR_BRIGHTNESS_AT_MIDNIGHT);
    }

    private void placeCameraInNoiseTile(Vec3 cameraPosition, Matrix4fc modelView) {
        Vector3d eye = this.inverseModelView.set(modelView).invert().transformPosition(this.eyeFromCamera.zero());
        this.cameraInNoiseTile.set(wrapIntoNoiseTile(cameraPosition.x + eye.x), (float) (cameraPosition.y + eye.y),
                wrapIntoNoiseTile(cameraPosition.z + eye.z));
    }

    private static float wrapIntoNoiseTile(double worldCoordinate) {
        double tile = AuroraNoiseTexture.TILE_BLOCKS;
        return (float) (worldCoordinate - Math.floor(worldCoordinate / tile) * tile);
    }

    private AuroraRenderer compiledRenderer() {
        if (this.renderer == null) {
            try {
                this.renderer = AuroraRenderer.create();
            } catch (IllegalStateException exception) {
                this.hasProgramFailed = true;
                throw exception;
            }
        }
        return this.renderer;
    }

    /**
     * The aurora's GL resources: the curtain search runs at half the target's resolution into an off-screen texture,
     * then a second program stretches that light over the full target, softened by a four-tap blur, and adds it to
     * the sky.
     */
    private static final class AuroraRenderer {
        private static final ResourceLocation MARCH_VERTEX_SHADER = ChaosLumen.id("shaders/example/aurora.vsh");
        private static final ResourceLocation MARCH_FRAGMENT_SHADER = ChaosLumen.id("shaders/example/aurora.fsh");
        private static final ResourceLocation UPSAMPLE_VERTEX_SHADER =
                ChaosLumen.id("shaders/example/aurora_upsample.vsh");
        private static final ResourceLocation UPSAMPLE_FRAGMENT_SHADER =
                ChaosLumen.id("shaders/example/aurora_upsample.fsh");
        private static final int SCREEN_TRIANGLE_VERTICES = 3;
        private static final int MATRIX3_VALUES = 9;
        private static final int VALUES_PER_COLUMN = 3;
        private static final double NEAR_PLANE_DEPTH = -1.0;
        private static final double FAR_PLANE_DEPTH = 1.0;
        private static final int AURORA_TEXTURE_UNIT = 0;
        private static final float NDC_SPAN = 2.0f;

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
        private final Matrix4d inverseViewProjection = new Matrix4d();
        private final Vector3d nearPoint = new Vector3d();
        private final Vector3d centerDirection = new Vector3d();
        private final Vector3d screenXStep = new Vector3d();
        private final Vector3d screenYStep = new Vector3d();
        private final float[] screenToRayDirectionValues = new float[MATRIX3_VALUES];
        private final HalfResolutionLight halfResolutionLight = new HalfResolutionLight();
        private final SavedGlState savedState = new SavedGlState();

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
            String compileLogs = attachShader(programId, GL20.GL_VERTEX_SHADER, vertexShader)
                    + attachShader(programId, GL20.GL_FRAGMENT_SHADER, fragmentShader);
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
            GL20.glShaderSource(shaderId, LumenShaderResources.load(file));
            GL20.glCompileShader(shaderId);
            String compileLog = GL20.glGetShaderInfoLog(shaderId);
            GL20.glAttachShader(programId, shaderId);
            GL20.glDeleteShader(shaderId);
            return compileLog;
        }

        void draw(Matrix4fc projection, Matrix4fc modelView, Vector3fc cameraInNoiseTile, float animationSeconds,
                float visibility) {
            aimRaysThroughScreen(projection, modelView);
            this.savedState.capture(AURORA_TEXTURE_UNIT);
            setFullScreenDrawState();
            GL30.glBindVertexArray(this.emptyVertexArrayId);
            marchCurtainsAtHalfResolution(projection, cameraInNoiseTile, animationSeconds, visibility);
            addLightToSky();
            this.savedState.restore();
        }

        private void aimRaysThroughScreen(Matrix4fc projection, Matrix4fc modelView) {
            this.inverseViewProjection.set(projection).mul(modelView, this.inverseViewProjection).invert();
            Vector3d center = rayDirectionThrough(0.0, 0.0, this.centerDirection);
            putColumn(0, rayDirectionThrough(1.0, 0.0, this.screenXStep).sub(center));
            putColumn(1, rayDirectionThrough(0.0, 1.0, this.screenYStep).sub(center));
            putColumn(2, center);
        }

        private Vector3d rayDirectionThrough(double screenX, double screenY, Vector3d dest) {
            this.inverseViewProjection.transformProject(screenX, screenY, NEAR_PLANE_DEPTH, this.nearPoint);
            return this.inverseViewProjection.transformProject(screenX, screenY, FAR_PLANE_DEPTH, dest)
                    .sub(this.nearPoint);
        }

        private void putColumn(int column, Vector3d values) {
            int first = column * VALUES_PER_COLUMN;
            this.screenToRayDirectionValues[first] = (float) values.x;
            this.screenToRayDirectionValues[first + 1] = (float) values.y;
            this.screenToRayDirectionValues[first + 2] = (float) values.z;
        }

        void delete() {
            GL20.glDeleteProgram(this.marchProgramId);
            GL20.glDeleteProgram(this.upsampleProgramId);
            GL30.glDeleteVertexArrays(this.emptyVertexArrayId);
            GL11.glDeleteTextures(this.noiseTextureId);
            this.halfResolutionLight.delete();
        }

        private void marchCurtainsAtHalfResolution(Matrix4fc projection, Vector3fc cameraInNoiseTile,
                float animationSeconds, float visibility) {
            this.halfResolutionLight.bindForDrawing(this.savedState.viewportWidth(),
                    this.savedState.viewportHeight());
            float radiansPerPixel = NDC_SPAN / (Math.abs(projection.m11()) * this.halfResolutionLight.height());
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.noiseTextureId);
            GL20.glUseProgram(this.marchProgramId);
            GL20.glUniformMatrix3fv(this.screenToRayDirectionLocation, false, this.screenToRayDirectionValues);
            GL20.glUniform1i(this.noiseSamplerLocation, AURORA_TEXTURE_UNIT);
            GL20.glUniform1f(this.noiseTileBlocksLocation, AuroraNoiseTexture.TILE_BLOCKS);
            GL20.glUniform3f(this.cameraPositionLocation, cameraInNoiseTile.x(), cameraInNoiseTile.y(),
                    cameraInNoiseTile.z());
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
    }

    /**
     * Half-resolution colour target the curtain march writes into: a 16-bit float texture so bright curtains keep
     * their range, resized whenever the sky target it is stretched over changes size.
     */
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
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, halfWidth, halfHeight, 0, GL11.GL_RGBA,
                    GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D,
                    this.textureId, 0);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, previousUnpackBuffer);
            this.width = halfWidth;
            this.height = halfHeight;
        }
    }

    /**
     * Tiling 256 x 256 noise the aurora shader reads instead of computing noise per pixel. Red and green are two
     * independent noises of the same kind, four cells along X, the direction the bands run, and two across the bands,
     * so the shader can turn them into a pair whose blend changes smoothly over time: it decides which stretches of a
     * band glow, how bright patches pulse and how brightness waves run along a band. Blue holds the ray streaks, narrow
     * along X, and alpha how high each group of rays reaches. One tile covers {@link #TILE_BLOCKS} blocks, so the
     * camera position is wrapped into one tile before it reaches the shader and stays precise at any distance from the
     * world origin.
     */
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
        private static final int NO_BUFFER = 0;

        private AuroraNoiseTexture() {
        }

        static int create() {
            ByteBuffer texels = MemoryUtil.memAlloc(SIZE * SIZE * CHANNELS);
            try {
                fillTexels(texels);
                return upload(texels);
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
                    texels.put(toByte(cellNoise(RAY_HEIGHT_SEED, u, v, RAY_HEIGHT_CELLS_ALONG_BAND,
                            RAY_CELLS_ACROSS_BANDS)));
                }
            }
            texels.flip();
        }

        private static float activityNoise(int seed, float u, float v) {
            return layeredNoise(seed, u, v, ACTIVITY_CELLS_ALONG_BAND, ACTIVITY_CELLS_ACROSS_BANDS, ACTIVITY_OCTAVES);
        }

        private static float layeredNoise(int seed, float u, float v, int firstOctaveCellsX, int firstOctaveCellsY,
                int octaves) {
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
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SIZE, SIZE, 0, GL11.GL_RGBA,
                    GL11.GL_UNSIGNED_BYTE, texels);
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

        /** How {@code glTexImage2D} reads rows from client memory; vanilla leaves its own values set after uploads. */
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
    }

    /** The GL state the aurora draw changes, captured before and restored after it so vanilla and the pack see none. */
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
            GL11.glViewport(this.viewport[VIEWPORT_X], this.viewport[VIEWPORT_Y], this.viewport[VIEWPORT_WIDTH],
                    this.viewport[VIEWPORT_HEIGHT]);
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
            GL14.glBlendFuncSeparate(this.blendSourceRgb, this.blendDestinationRgb, this.blendSourceAlpha,
                    this.blendDestinationAlpha);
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
