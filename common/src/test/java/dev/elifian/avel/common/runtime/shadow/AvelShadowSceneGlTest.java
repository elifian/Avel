//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.shadow;

import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.REDRAW_COLOR;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.REDRAW_DEPTH;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.TRANSLUCENT_GEOMETRY;
import static dev.elifian.avel.common.runtime.shadow.AvelShadowStepContext.plan;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities.EntityGroup;
import dev.elifian.avel.common.runtime.texture.target.AvelShadowDirtyRegion;
import dev.elifian.avel.common.runtime.uniform.view.AvelShadowMatrices.CacheUpdate;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.common.engine.gpu.gl.AvelGlTestExecutors;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlExecutor;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws the same moving casters with a scene that redraws every shadow frame and with one that caches the static
 * casters through full, kept and split updates, on a hidden GL 4.6 core context: after every frame both shadow maps
 * hold the same depth and color texels.
 */
class AvelShadowSceneGlTest {
    private static final int RESOLUTION = 16;
    private static final float DELTA = 1.0e-6f;
    private static final float[] CLEAR_COLOR = {1.0f, 1.0f, 1.0f, 1.0f};
    private static final List<CacheUpdate> UPDATES = List.of(CacheUpdate.DIRECT, CacheUpdate.FULL, CacheUpdate.KEEP, CacheUpdate.KEEP, CacheUpdate.FIRST_HALF, CacheUpdate.SECOND_HALF, CacheUpdate.KEEP, CacheUpdate.KEEP, CacheUpdate.FULL, CacheUpdate.KEEP);
    private static final String FRAGMENT = """
            #version 150
            uniform float casterDepth;
            uniform vec4 casterColor;
            out vec4 color;
            void main() {
                gl_FragDepth = casterDepth;
                color = casterColor;
            }
            """;

    @TempDir
    Path programCache;

    @Test
    void cachedUpdatesKeepTheTexelsOfAFullRedraw() {
        AvelGlTestExecutors.run(this.programCache, executor -> compare(executor, 1));
    }

    @Test
    void heldEntityCastersKeepTheDepthOfAFullRedraw() {
        AvelGlTestExecutors.run(this.programCache, executor -> compare(executor, 3));
    }

    /**
     * Draws UPDATES with both scenes; with an entity cadence above 1 the other entities stand still, as held casters
     * assume, and only depth is compared: held casters keep their depth, not their shadowcolor.
     */
    private static void compare(ChaosGlExecutor executor, int entityCadence) {
        Casters casters = new Casters(executor);
        Shadow redraw = new Shadow(executor, casters, 1);
        Shadow cached = new Shadow(executor, casters, entityCadence);
        try {
            for (int frame = 0; frame < UPDATES.size(); frame++) {
                CacheUpdate update = UPDATES.get(frame);
                casters.frame = frame;
                casters.areOthersStill = entityCadence > 1;
                redraw.draw(CacheUpdate.DIRECT);
                cached.draw(update);
                String what = "cadence " + entityCadence + ", frame " + frame + " " + update;
                assertArrayEquals(read(executor, redraw.depth), read(executor, cached.depth), DELTA, what + ": depth");
                if (entityCadence == 1) assertArrayEquals(read(executor, redraw.color), read(executor, cached.color), DELTA, what + ": color");
            }
            assertEquals(List.of(), cached.problems, "the cache merge builds");
        } finally {
            redraw.close();
            cached.close();
            casters.close();
        }
    }

    private static float[] read(ChaosGpuExecutor executor, ChaosGpuTexture texture) {
        FloatBuffer texels = MemoryUtil.memAllocFloat(texture.width() * texture.height() * 4);
        try {
            executor.readTexture(texture, texels);
            float[] values = new float[texels.capacity()];
            texels.get(values);
            return values;
        } finally {
            MemoryUtil.memFree(texels);
        }
    }

    /** One shadow map with its scene; a redraw frame clears it the way the plan clears SHADOW_REDRAW targets. */
    private static final class Shadow implements AvelShadowScene.Host {
        private final ChaosGpuExecutor executor;
        private final Casters casters;
        private final int entityCadence;
        private final ChaosGpuTexture depth;
        private final ChaosGpuTexture color;
        private final ChaosGpuRenderTarget live;
        private final AvelShadowStepContext context;
        private final AvelShadowScene scene;
        private final List<String> problems = new ArrayList<>();
        private CacheUpdate planned = CacheUpdate.DIRECT;

        Shadow(ChaosGpuExecutor executor, Casters casters, int entityCadence) {
            this.executor = executor;
            this.casters = casters;
            this.entityCadence = entityCadence;
            this.depth = executor.createTexture2D("shadowtex0", ChaosGpuTextureFormat.DEPTH32F, RESOLUTION, RESOLUTION, 1);
            this.color = executor.createTexture2D("shadowcolor0", ChaosGpuTextureFormat.RGBA8, RESOLUTION, RESOLUTION, 1);
            this.live = executor.createRenderTarget("shadow", new ChaosGpuTexture[]{this.color}, this.depth);
            this.context = new AvelShadowStepContext(executor, this.depth, this.color, RESOLUTION);
            this.scene = new AvelShadowScene(executor, this, this.problems::add);
            AvelFramePlan plan = AvelGraphCompiler.compile(plan(REDRAW_DEPTH, REDRAW_COLOR, TRANSLUCENT_GEOMETRY), "minecraft:overworld");
            this.context.bind(plan);
            this.scene.bind(plan, resource -> ChaosGpuTextureFormat.RGBA8);
        }

        void draw(CacheUpdate update) {
            this.planned = update;
            if (this.scene.beginFrame(true, RESOLUTION)) {
                this.executor.clearColorAttachments(this.live, CLEAR_COLOR);
                this.executor.clearDepth(this.live, 1.0f);
            }
            this.context.drawSteps(this.scene, id -> {
            });
        }

        void close() {
            this.scene.close();
            this.live.close();
            this.depth.close();
            this.color.close();
        }

        private void cast(int[] rect, float casterDepth, float[] casterColor) {
            this.casters.draw(this.context.drawColor(), this.context.drawDepth(), rect, casterDepth, casterColor);
        }

        @Override
        public CacheUpdate plannedUpdate() {
            return this.planned;
        }

        @Override
        public void disableCache() {
            this.problems.add("cache disabled");
        }

        @Override
        public int entityCadence() {
            return this.entityCadence;
        }

        @Override
        public boolean redrawsOwnCasters() {
            return false;
        }

        @Override
        public float distortion() {
            return 0.0f;
        }

        @Override
        public boolean drawsTerrain() {
            return true;
        }

        @Override
        public boolean castsTranslucentTerrain() {
            return true;
        }

        @Override
        public void beginPass() {
        }

        @Override
        public void enterPass() {
        }

        /** Texel t of the map sees world coordinate 2 * (t - 8) on both axes. */
        @Override
        public void beginDirtyRegion(AvelShadowDirtyRegion dirtyRegion) {
            dirtyRegion.begin(new Matrix4f(), new Matrix4f().ortho(-16.0f, 16.0f, -16.0f, 16.0f, -16.0f, 16.0f), 0.0, 0.0, 0.0);
        }

        @Override
        public void leavePass() {
        }

        @Override
        public void endPass(CacheUpdate performed) {
        }

        @Override
        public boolean beginTerrain(View view) {
            return false;
        }

        @Override
        public void endTerrain(boolean isSodiumDrawingTerrain) {
        }

        /** Terrain covers the left half; a split update draws its left quarter, then its right quarter. */
        @Override
        public void drawOpaqueTerrain(View view, boolean isSodiumDrawingTerrain, CacheUpdate update) {
            int[] rect = switch (update) {
                case FIRST_HALF -> new int[]{0, 0, 4, RESOLUTION};
                case SECOND_HALF -> new int[]{4, 0, 4, RESOLUTION};
                default -> new int[]{0, 0, 8, RESOLUTION};
            };
            cast(rect, 0.5f, new float[]{0.0f, 0.0f, 1.0f, 1.0f});
        }

        /** Water across the terrain edge, in front of the terrain and behind the entities. */
        @Override
        public void drawTranslucentTerrain(View view, boolean isSodiumDrawingTerrain) {
            cast(new int[]{6, 0, 6, RESOLUTION}, 0.3f, new float[]{0.0f, 1.0f, 0.0f, 0.5f});
        }

        @Override
        public void drawEntities(EntityGroup group, AvelShadowDirtyRegion dirtyRegion) {
            if (group != EntityGroup.PLAYER) {
                int[] other = this.casters.other();
                cast(other, 0.25f, new float[]{1.0f, 0.0f, 0.0f, 1.0f});
                Casters.markDirty(dirtyRegion, other);
            }
            if (group != EntityGroup.OTHERS) {
                int[] player = this.casters.player();
                cast(player, 0.2f, new float[]{1.0f, 1.0f, 0.0f, 1.0f});
                Casters.markDirty(dirtyRegion, player);
            }
        }

        @Override
        public void drawBlockEntities(AvelShadowDirtyRegion dirtyRegion) {
        }

        @Override
        public void drawModCasters(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
        }

        @Override
        public void drawSubLevels(boolean isTranslucentPass, AvelShadowDirtyRegion dirtyRegion) {
        }

        @Override
        public void beginStaticCasters(boolean drawsFreshView) {
        }

        @Override
        public void endStaticCasters(boolean drawsFreshView) {
        }

        @Override
        public void releaseShader() {
        }
    }

    /** Draws flat rectangles at one depth and color through the viewport, which unlike a scissor leaves clears alone; frame moves the entities. */
    private static final class Casters {
        private final ChaosGpuExecutor executor;
        private final ChaosGpuPipeline pipeline;
        private final int depthUniform;
        private final int colorUniform;
        private final Map<List<ChaosGpuTexture>, ChaosGpuRenderTarget> targets = new HashMap<>();
        private int frame;
        private boolean areOthersStill;

        Casters(ChaosGpuExecutor executor) {
            this.executor = executor;
            ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw("caster", ChaosGpuShaderSource.raw("caster vertex", """
                    #version 150
                    void main() {
                        vec2 corner = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                        gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
                    }
                    """), ChaosGpuShaderSource.raw("caster fragment", FRAGMENT));
            this.pipeline = executor.createPipeline(descriptor.fragmentOutput("color", 0));
            this.depthUniform = this.pipeline.uniform("casterDepth");
            this.colorUniform = this.pipeline.uniform("casterColor");
        }

        int[] other() {
            int x = this.areOthersStill ? 9 : 1 + this.frame % 10;
            return new int[]{x, 6, 3, 3};
        }

        int[] player() {
            return new int[]{1 + (this.frame * 3) % 12, 12, 2, 2};
        }

        /** Marks the world box over rect dirty; see {@link Shadow#beginDirtyRegion}. */
        static void markDirty(AvelShadowDirtyRegion dirtyRegion, int[] rect) {
            dirtyRegion.addBox(2.0 * (rect[0] - 8), 2.0 * (rect[1] - 8), -1.0, 2.0 * (rect[0] + rect[2] - 8), 2.0 * (rect[1] + rect[3] - 8), 1.0);
        }

        void draw(ChaosGpuTexture color, ChaosGpuTexture depth, int[] rect, float casterDepth, float[] casterColor) {
            ChaosGpuRenderTarget target = this.targets.computeIfAbsent(List.of(color, depth), key -> this.executor.createRenderTarget("caster target", new ChaosGpuTexture[]{color}, depth));
            ChaosGpuRenderState state = ChaosGpuRenderState.create()
                    .depthWrite(true)
                    .colorWrite(true)
                    .depthTestLessEqual()
                    .cullMode(ChaosGpuRenderState.CullMode.NONE)
                    .polygonOffset(0.0f, 0.0f)
                    .blend(ChaosGpuBlend.OFF)
                    .noScissor()
                    .viewport(rect[0], rect[1], rect[2], rect[3]);
            ChaosGpuRenderPass pass = this.executor.beginRenderPass("caster");
            try {
                pass.setPipeline(this.pipeline);
                pass.setRenderTarget(target);
                pass.setDrawBuffers(new int[]{0});
                pass.setRenderState(state);
                pass.uniformFloat(this.depthUniform, casterDepth);
                pass.uniformFloat4(this.colorUniform, casterColor[0], casterColor[1], casterColor[2], casterColor[3]);
                pass.drawFullscreen();
            } finally {
                pass.close();
            }
        }

        void close() {
            for (ChaosGpuRenderTarget target : this.targets.values()) target.close();
            this.pipeline.close();
        }
    }
}
