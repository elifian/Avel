package dev.elifian.avel.common.compat.distanthorizons;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTransparency;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShadowCullingFrustum;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeApplyShaderRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderCleanupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeTextureClearEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.core.api.internal.ClientApi;
import com.seibel.distanthorizons.core.api.internal.rendering.DhRenderState;
import com.seibel.distanthorizons.core.dependencyInjection.ModAccessorInjector;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import com.seibel.distanthorizons.core.wrapperInterfaces.modAccessor.IIrisAccessor;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.geometry.AvelGeometry;
import dev.elifian.avel.common.api.geometry.AvelGeometryDraw;
import dev.elifian.avel.common.api.geometry.AvelGeometryLayer;
import dev.elifian.avel.common.api.geometry.AvelGeometryShadow;
import dev.elifian.avel.common.api.geometry.AvelGeometrySource;
import dev.elifian.avel.common.api.geometry.AvelVertexFormat;
import dev.elifian.avel.common.api.pack.AvelPackInfo;
import dev.elifian.avel.common.api.shader.AvelUniformProvider;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.config.AvelSetting;
import dev.elifian.avel.common.mixin.compat.distanthorizons.access.LodQuadTreeAccessor;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.frame.AvelVanillaFade;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.uniform.AvelUniformTables;
import dev.elifian.avel.common.shader.host.AvelIntegrationUniforms;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import org.joml.Matrix4f;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
//$$ import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
//$$ import com.seibel.distanthorizons.api.objects.math.DhApiVec3i;
//$$ import com.seibel.distanthorizons.common.render.blaze.wrappers.buffer.BlazeVertexBufferWrapper;
//$$ import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.BlazeBlockTextureAtlas;
//$$ import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.BlazeTextureWrapper;
//$$ import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer;
//$$ import com.seibel.distanthorizons.core.util.math.DhVec3d;
//$$ import com.seibel.distanthorizons.core.util.objects.SortedArraySet;
//$$ import dev.elifian.avel.common.AvelWorldPhase;
//$$ import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuAttributeType;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInputDescriptor;
//$$ import java.util.WeakHashMap;
//#else
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import com.seibel.distanthorizons.common.render.openGl.terrain.GlBlockTextureAtlas;
//#endif
//#if MC < 26.3
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
//#endif

public final class AvelDhIntegration {
    private static final String SOURCE_ID = "distanthorizons";
    private static final String MODEL_OFFSET = "avel_dhModelOffset";
    private static final int BLOCKS_PER_CHUNK = 16;

    private static final String FRAGMENT = AvelShaderResources.load("compat/distant_horizons/fragment.glsl");
    private static final AvelVertexFormat FORMAT = new AvelVertexFormat("distant_horizons", List.of("uvec4 avel_dhPosition", "vec4 avel_dhColor", "uvec4 avel_dhData"), AvelShaderResources.load("compat/distant_horizons/vertex_declarations.glsl"), AvelShaderResources.load("compat/distant_horizons/vertex_init.glsl"), FRAGMENT, true);
    private static final List<Block> MATERIAL_BLOCKS = List.of(Blocks.STONE, Blocks.OAK_LEAVES, Blocks.STONE, Blocks.OAK_LOG, Blocks.IRON_BLOCK, Blocks.DIRT, Blocks.LAVA, Blocks.DEEPSLATE, Blocks.SNOW_BLOCK, Blocks.SAND, Blocks.TERRACOTTA, Blocks.NETHERRACK, Blocks.WATER, Blocks.GRASS_BLOCK, Blocks.AIR, Blocks.GLOWSTONE);
    private static final String[] MATERIAL_BLOCK_UNIFORMS = IntStream.range(0, MATERIAL_BLOCKS.size()).mapToObj("avel_dhMaterialBlocks[%d]"::formatted).toArray(String[]::new);
    private static final float AUTO_OVERDRAW_PREVENTION = -1.0f;
    private static final float NEAR_PLANE_RATIO = 0.2f;
    private static final float MIN_NEAR_PLANE = 0.05f;
    private static final int POSITION_ATTRIBUTE = 0;
    private static final int COLOR_ATTRIBUTE = 1;
    private static final int DATA_ATTRIBUTE = 2;
    private static final int ATTRIBUTE_COMPONENTS = 4;
    private static final int COLOR_OFFSET = 8;
    private static final int DATA_OFFSET = 12;
    private static final int GAP_BUCKET_BLOCKS = 16;
    /** Radians of the view around the camera missing LOD sections must cover before they bound the drawn reach; lone holes, such as a section that failed to generate, stay open instead of pulling the fog in. */
    private static final double GAP_ANGLE = Math.PI / 4.0;

    private final AvelApi api;
    private final AvelGeometry geometry;
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();
    private final Matrix4f projectionInverse = new Matrix4f();
    private final Matrix4f shadowModelView = new Matrix4f();
    private final Matrix4f shadowProjection = new Matrix4f();
    private final DhMat4f dhShadowModelView = new DhMat4f();
    private final DhMat4f dhShadowProjection = new DhMat4f();
    private final AvelDhShadowFrustum shadowFrustum = new AvelDhShadowFrustum();
    private float nearPlane = 0.1f;
    private float farPlane = 1.0f;
    private boolean isPackActive;
    private boolean isNativePack;
    private float overdrawPrevention = AUTO_OVERDRAW_PREVENTION;
    private boolean isOpaqueOnly;
    private boolean isDrawingShadow;
    private AvelGeometryDraw draw;
    private int modelOffset = -1;
    /** Whether the last camera or shadow pass found no pack program; a deferred program misses for a few frames after a plan swaps in, so every pass asks again. */
    private boolean isDrawUnavailable;
    private boolean isShadowDrawUnavailable;
    private boolean isVertexArrayBound;
    private boolean isRenderListFromShadow;
    /** Horizontal block distance from the camera at which LOD sections not generated yet start to cover GAP_ANGLE, as of the last camera pass. */
    private int generatedReach = Integer.MAX_VALUE;
    /** Summed angular width of missing sections per GAP_BUCKET_BLOCKS of distance; reused across frames. */
    private float[] gapAngles = new float[0];
    //#if MC < 26.3
    private final TerrainProgram terrainProgram = new TerrainProgram();
    private boolean isTerrainProgramBound;
    //#endif
    private static AvelDhIntegration instance;

    private AvelDhIntegration(AvelApi api) {
        this.api = api;
        this.geometry = api.geometry();
    }

    public static void register(AvelApi api) {
        AvelDhIntegration integration = new AvelDhIntegration(api);
        instance = integration;
        api.geometry().register(new AvelGeometrySource(SOURCE_ID, FORMAT, AvelDistantHorizonsPrograms.TERRAIN, AvelDistantHorizonsPrograms.WATER, "dhProjection", AvelDhIntegration::renderDistance, integration::drawnReach, new AvelGeometryShadow(AvelDistantHorizonsPrograms.SHADOW, AvelDistantHorizonsPrograms.SHADOW_FLAG, integration::drawShadow, AvelDhIntegration::shadowRenderDistance), AvelDistantHorizonsPrograms.MACROS));
        api.registerUniformProvider(integration.new Uniforms());
        //#if MC < 26.3
        ModAccessorInjector.INSTANCE.bind(IIrisAccessor.class, integration.new ShaderPackAccessor());
        //#endif
        DhApi.events.bind(DhApiAfterDhInitEvent.class, new DhApiAfterDhInitEvent() {
            @Override
            public void afterDistantHorizonsInit(DhApiEventParam<Void> event) {
                //#if MC >= 26.3
                //$$ ModAccessorInjector.INSTANCE.bind(IIrisAccessor.class, integration.new ShaderPackAccessor());
                //#endif
                integration.bindRenderEvents();
                api.registerListener(new AvelListener() {
                    @Override
                    public void frameBegin(float partialTick) {
                        //#if MC >= 26.3
                        //$$ integration.resetFrameUploads();
                        //#endif
                        integration.syncPackState();
                    }

                    @Override
                    public void packLoaded(AvelPackInfo pack, boolean isReload) {
                        integration.isNativePack = pack.isNative();
                    }

                    @Override
                    public void packUnloaded(AvelPackInfo pack) {
                        integration.isNativePack = false;
                    }
                });
            }
        });
    }

    public static void renderListBuilt(LodQuadTree tree, double cameraX, double cameraZ) {
        if (instance == null) return;
        instance.isRenderListFromShadow = instance.isDrawingShadow;
        if (!instance.isDrawingShadow) instance.measureGeneratedReach((LodQuadTreeAccessor) tree, cameraX, cameraZ);
    }

    private void measureGeneratedReach(LodQuadTreeAccessor tree, double cameraX, double cameraZ) {
        int reach = renderDistance();
        int buckets = reach / GAP_BUCKET_BLOCKS + 1;
        if (this.gapAngles.length < buckets) this.gapAngles = new float[buckets];
        else Arrays.fill(this.gapAngles, 0, buckets, 0.0f);
        WorldBorder border = Minecraft.getInstance().level.getWorldBorder();
        this.addGaps(tree.avel$missingGenerationPositions(), border, cameraX, cameraZ, buckets);
        this.addGaps(tree.avel$queuedGenerationPositions(), border, cameraX, cameraZ, buckets);
        this.generatedReach = reach;
        float covered = 0.0f;
        for (int i = 0; i < buckets; i++) {
            covered += this.gapAngles[i];
            if (covered >= GAP_ANGLE) {
                this.generatedReach = i * GAP_BUCKET_BLOCKS;
                return;
            }
        }
    }

    /** Sections past the world border never generate, so they are skipped. */
    private void addGaps(Set<Long> sections, WorldBorder border, double cameraX, double cameraZ, int buckets) {
        for (long section : sections) {
            int minX = DhSectionPos.getMinCornerBlockX(section);
            int minZ = DhSectionPos.getMinCornerBlockZ(section);
            int width = DhSectionPos.getBlockWidth(section);
            if (minX + width <= border.getMinX() || minX >= border.getMaxX() || minZ + width <= border.getMinZ() || minZ >= border.getMaxZ()) continue;
            double dx = Math.max(Math.max(minX - cameraX, cameraX - (minX + width)), 0.0);
            double dz = Math.max(Math.max(minZ - cameraZ, cameraZ - (minZ + width)), 0.0);
            double distance = Math.sqrt(dx * dx + dz * dz);
            int bucket = (int) (distance / GAP_BUCKET_BLOCKS);
            if (bucket < buckets) this.gapAngles[bucket] += (float) Math.min(width / Math.max(distance, 1.0), 2.0 * Math.PI);
        }
    }

    /** LODs end at the configured distance or, while Distant Horizons still generates, where the sections it lacks close in. */
    private int drawnReach() {
        return Math.min(renderDistance(), this.generatedReach);
    }

    public static boolean isPackRendering() {
        return instance != null && instance.isPackActive;
    }

    public static void beforeDeferredPass(RenderParam params) {
        if (instance != null && instance.isRenderListFromShadow) {
            params.renderBufferHandler.buildRenderList(params);
            instance.isRenderListFromShadow = false;
        }
    }

    private static int renderDistance() {
        if (DhApi.Delayed.configs == null || !Boolean.TRUE.equals(DhApi.Delayed.configs.graphics().renderingEnabled().getValue())) {
            return 0;
        }
        return DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue() * BLOCKS_PER_CHUNK;
    }

    private static int shadowRenderDistance() {
        return setting(AvelConfig.DISTANT_HORIZONS_SHADOWS) ? renderDistance() : 0;
    }

    private static boolean setting(AvelSetting<Boolean> setting) {
        return AvelRuntimeManager.get().setting(setting);
    }

    private void bindRenderEvents() {
        DhApi.events.bind(DhApiBeforeRenderSetupEvent.class, new DhApiBeforeRenderSetupEvent() {
            @Override
            public void beforeSetup(DhApiEventParam<DhApiRenderParam> event) {
                beginFrame(event.value);
            }
        });
        DhApi.events.bind(DhApiBeforeRenderPassEvent.class, new DhApiBeforeRenderPassEvent() {
            @Override
            public void beforeRender(DhApiEventParam<DhApiRenderParam> event) {
                beginPass(event.value.renderPass);
            }
        });
        DhApi.events.bind(DhApiBeforeRenderCleanupEvent.class, new DhApiBeforeRenderCleanupEvent() {
            @Override
            public void beforeCleanup(DhApiEventParam<DhApiRenderParam> event) {
                endPass();
            }
        });
        DhApi.events.bind(DhApiBeforeTextureClearEvent.class, new DhApiBeforeTextureClearEvent() {
            @Override
            public void beforeClear(DhApiCancelableEventParam<DhApiRenderParam> event) {
                cancelWhilePackActive(event);
            }
        });
        DhApi.events.bind(DhApiBeforeApplyShaderRenderEvent.class, new DhApiBeforeApplyShaderRenderEvent() {
            @Override
            public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
                cancelWhilePackActive(event);
            }
        });
        DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DhApiBeforeFogRenderEvent() {
            @Override
            public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
                cancelWhilePackActive(event);
            }
        });
    }

    private void beginFrame(DhApiRenderParam params) {
        if (!this.isDrawingShadow) {
            float nearDistance = Math.min(NEAR_PLANE_RATIO * AvelVanillaFade.end(), nearestUnmeshedColumn());
            this.nearPlane = Math.max(Math.min(params.nearClipPlane, nearDistance / frustumCornerScale(params.mcProjectionMatrix)), MIN_NEAR_PLANE);
            this.farPlane = params.farClipPlane;
        }
        syncPackState();
    }

    // Distant Horizons assumes a 70 degree fov; NEAR_PLANE_RATIO of the vanilla radius at the real corners matches its own choice under shader packs. Meshed vanilla columns hide LODs in the shader, unmeshed ones must stay past the near plane.
    private static float frustumCornerScale(DhApiMat4f projection) {
        return (float) Math.sqrt(1.0 + 1.0 / (projection.m00 * projection.m00) + 1.0 / (projection.m11 * projection.m11));
    }

    private static float nearestUnmeshedColumn() {
        return AvelWorld.runtime().nearestUnmeshedColumn();
    }

    private void syncPackState() {
        boolean isActive = this.api.isActive();
        syncOverdrawPrevention(isActive && this.isNativePack);
        syncTransparency(isActive && !setting(AvelConfig.DISTANT_HORIZONS_TRANSLUCENT));
        //#if MC < 26.3
        syncTerrainProgram(isActive && !(this.isDrawingShadow ? this.isShadowDrawUnavailable : this.isDrawUnavailable));
        //#endif
        if (isActive == this.isPackActive) return;
        this.isPackActive = isActive;
        DhApi.Delayed.renderProxy.setDeferTransparentRendering(isActive);
        if (isActive) {
            DhApi.Delayed.configs.graphics().ambientOcclusion().enabled().setValue(false);
            DhApi.Delayed.configs.graphics().genericRendering().cloudRenderingEnabled().setValue(false);
        } else {
            DhApi.Delayed.configs.graphics().ambientOcclusion().enabled().clearValue();
            DhApi.Delayed.configs.graphics().genericRendering().cloudRenderingEnabled().clearValue();
        }
    }

    private void syncOverdrawPrevention(boolean drawsNativePack) {
        IDhApiConfigValue<Float> config = DhApi.Delayed.configs.graphics().overdrawPreventionRadius();
        float wanted = drawsNativePack && config.getTrueValue() < 0.0f ? vanillaOverdrawPrevention(Minecraft.getInstance().options.getEffectiveRenderDistance()) : AUTO_OVERDRAW_PREVENTION;
        if (wanted == this.overdrawPrevention) return;
        this.overdrawPrevention = wanted;
        if (wanted == AUTO_OVERDRAW_PREVENTION) config.clearValue();
        else config.setValue(wanted);
    }

    private void syncTransparency(boolean isOpaqueOnly) {
        if (isOpaqueOnly == this.isOpaqueOnly) return;
        this.isOpaqueOnly = isOpaqueOnly;
        IDhApiConfigValue<EDhApiTransparency> config = DhApi.Delayed.configs.graphics().transparency();
        if (isOpaqueOnly) config.setValue(EDhApiTransparency.DISABLED);
        else config.clearValue();
    }

    private static float vanillaOverdrawPrevention(int renderDistance) {
        if (renderDistance <= 2) return 0.2f;
        if (renderDistance <= 4) return 0.3f;
        if (renderDistance <= 6) return 0.6f;
        return renderDistance <= 10 ? 0.8f : 0.9f;
    }

    private void beginPass(EDhApiRenderPass pass) {
        endPass();
        if (!this.isPackActive || pass == EDhApiRenderPass.OPAQUE_AND_TRANSPARENT) return;
        if (this.isDrawingShadow) {
            if (pass == EDhApiRenderPass.OPAQUE && this.geometry.shadowView(this.shadowModelView, this.shadowProjection)) {
                open(AvelGeometryLayer.SHADOW, this.shadowModelView, this.shadowProjection);
            }
            return;
        }
        if (this.geometry.modelView(this.modelView) && this.geometry.projection(this.nearPlane, this.farPlane, this.projection)) {
            AvelGeometryLayer layer = pass == EDhApiRenderPass.OPAQUE ? AvelGeometryLayer.OPAQUE : AvelGeometryLayer.TRANSLUCENT;
            open(layer, this.modelView, this.projection);
        }
    }

    private void open(AvelGeometryLayer layer, Matrix4f modelView, Matrix4f projection) {
        this.draw = this.geometry.begin(SOURCE_ID, layer);
        this.isVertexArrayBound = false;
        if (layer == AvelGeometryLayer.SHADOW) this.isShadowDrawUnavailable = this.draw == null;
        else this.isDrawUnavailable = this.draw == null;
        if (this.draw == null) return;
        this.draw.setMatrices(modelView, projection);
        this.modelOffset = this.draw.uniform(MODEL_OFFSET);
        for (int material = 0; material < MATERIAL_BLOCKS.size(); material++) {
            this.draw.uniform1f(this.draw.uniform(MATERIAL_BLOCK_UNIFORMS[material]), this.api.materials().blockId(MATERIAL_BLOCKS.get(material)));
        }
    }

    private void drawShadow() {
        DhRenderState state = ClientApi.RENDER_STATE;
        if (!this.isPackActive || !setting(AvelConfig.DISTANT_HORIZONS_SHADOWS) || !state.unableToRenderBecause().isEmpty() || !this.geometry.shadowView(this.shadowModelView, this.shadowProjection)) {
            return;
        }
        DhMat4f cameraModelView = state.mcModelViewMatrix;
        DhMat4f cameraProjection = state.mcProjectionMatrix;
        this.dhShadowModelView.set(this.shadowModelView);
        this.dhShadowProjection.set(this.shadowProjection);
        Minecraft minecraft = Minecraft.getInstance();
        this.shadowFrustum.set(this.shadowModelView, this.shadowProjection, minecraft.gameRenderer.getMainCamera().getPosition(), minecraft.options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK);
        state.mcModelViewMatrix = this.dhShadowModelView;
        state.mcProjectionMatrix = this.dhShadowProjection;
        DhApi.overrides.bind(IDhApiShadowCullingFrustum.class, this.shadowFrustum);
        this.isDrawingShadow = true;
        try {
            ClientApi.INSTANCE.renderLods();
        } finally {
            this.isDrawingShadow = false;
            endPass();
            DhApi.overrides.unbind(IDhApiShadowCullingFrustum.class, this.shadowFrustum);
            state.mcModelViewMatrix = cameraModelView;
            state.mcProjectionMatrix = cameraProjection;
        }
    }

    private void endPass() {
        this.isVertexArrayBound = false;
        if (this.draw == null) return;
        this.draw.close();
        this.draw = null;
    }

    private void cancelWhilePackActive(DhApiCancelableEventParam<?> event) {
        if (this.isPackActive) event.cancelEvent();
    }

    private final class ShaderPackAccessor implements IIrisAccessor {
        @Override
        public String getModName() {
            return SOURCE_ID;
        }

        @Override
        public boolean isShaderPackInUse() {
            return isPackActive;
        }

        @Override
        public boolean isRenderingShadowPass() {
            return isDrawingShadow;
        }

        @Override
        public boolean isReverseZDuringShaders() {
            return false;
        }

        // Distant Horizons refuses its Blaze3D engine under an accessor without it; Avel draws Blaze buffers only on 26.3.
        @Override
        public boolean supportsMultiBackend() {
            //#if MC >= 26.3
            //$$ return true;
            //#else
            return false;
            //#endif
        }

        @Override
        public int getFramebufferDepthTextureId(Object framebuffer) {
            return -1;
        }
    }

    private final class Uniforms implements AvelUniformProvider {
        @Override
        public String id() {
            return SOURCE_ID;
        }

        @Override
        public String prefix() {
            return "";
        }

        @Override
        public void declare(Declarations declarations) {
            AvelUniformTables.declare(declarations, AvelIntegrationUniforms.DISTANT_HORIZONS);
        }

        @Override
        public void update(Writer writer, float partialTick) {
            // Bound before Distant Horizons is ready, so packs read cleared far depth rather than an unbound texture next to a zero projection.
            //#if MC >= 26.3
            //$$ ChaosGpuTexture depth = geometry.depthTexture(SOURCE_ID, false);
            //#else
            int depth = geometry.depthTexture(SOURCE_ID, false);
            //#endif
            writer.sampler("dhDepthTex", depth);
            writer.sampler("dhDepthTex0", depth);
            writer.sampler("dhDepthTex1", geometry.depthTexture(SOURCE_ID, true));
            Matrix4f current = AvelDhIntegration.this.projection;
            AvelDhIntegration.this.previousProjection.set(current);
            if (DhApi.Delayed.configs == null || !geometry.projection(nearPlane, farPlane, current)) return;
            writer.mat4("dhProjection", current);
            writer.mat4("dhProjectionInverse", projectionInverse.set(current).invert());
            writer.mat4("dhPreviousProjection", previousProjection);
            writer.floatValue("dhNearPlane", nearPlane);
            writer.floatValue("dhFarPlane", farPlane);
            writer.intValue("dhRenderDistance", DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue() * BLOCKS_PER_CHUNK);
            //#if MC >= 26.3
            //$$ writer.sampler("avel_dhBlockAtlas", blockAtlas());
            //#else
            writer.sampler("avel_dhBlockAtlas", GlBlockTextureAtlas.INSTANCE.getTextureId());
            //#endif
        }
    }

    //#if MC >= 26.3
    //$$ private static final int OPAQUE_LAYER = 1;
    //$$ private static final int DEFERRED_LAYER = 2;
//$$
    //$$ private final Map<BlazeVertexBufferWrapper, LodVertexInput> vertexInputs = new WeakHashMap<>();
    //$$ private int claimedLayers;
//$$
    //$$ /** One DH hook per frame draws each layer; opaque LODs record ChaosGpu commands, so they draw before the main render pass opens and start the opaque terrain phase. */
    //$$ public static boolean claimLodLayer(boolean isDeferred) {
        //$$ if (instance == null || !instance.isPackActive || instance.isDrawingShadow) return true;
        //$$ if (isDeferred) return instance.claimLayer(DEFERRED_LAYER, AvelWorldPhase.TERRAIN_TRANSLUCENT);
        //$$ if (!instance.claimLayer(OPAQUE_LAYER, AvelWorldPhase.SKY)) return false;
        //$$ AvelWorldFrame.enterPhase(AvelWorldPhase.TERRAIN_OPAQUE);
        //$$ return true;
    //$$ }
//$$
    //$$ /** Draws the LOD buffers with the pack program in place of DH's own terrain renderer; false leaves the pass to DH. */
    //$$ public static boolean drawTerrain(RenderParam params, EDhApiTerrainRenderPass pass) {
        //$$ if (instance == null || !instance.isPackActive) return false;
        //$$ SortedArraySet<LodBufferContainer> containers = params.renderBufferHandler.getColumnRenderBuffers(params);
        //$$ if (containers == null) return false;
        //$$ instance.drawContainers(params.exactCameraPosition, pass, params.renderDefinition.getTerrainVertexFormat().bytesPerVertex, containers);
        //$$ return true;
    //$$ }
//$$
    //$$ private boolean claimLayer(int layer, AvelWorldPhase phase) {
        //$$ if ((this.claimedLayers & layer) != 0 || (layer == DEFERRED_LAYER && (this.claimedLayers & OPAQUE_LAYER) == 0)) return false;
        //$$ if (!AvelWorld.runtime().isDrawingGbuffers(phase)) return false;
        //$$ this.claimedLayers |= layer;
        //$$ return true;
    //$$ }
//$$
    //$$ private void drawContainers(DhVec3d camera, EDhApiTerrainRenderPass pass, int vertexStride, SortedArraySet<LodBufferContainer> containers) {
        //$$ beginPass(pass == EDhApiTerrainRenderPass.TRANSPARENT ? EDhApiRenderPass.TRANSPARENT : EDhApiRenderPass.OPAQUE);
        //$$ if (this.draw == null) return;
        //$$ try {
            //$$ ChaosGpuExecutor executor = ChaosGpu.executor();
            //$$ GpuBuffer indexSource = null;
            //$$ ChaosGpuBuffer indices = null;
            //$$ for (int index = 0; index < containers.size(); index++) {
                //$$ LodBufferContainer container = containers.get(index);
                //$$ DhApiVec3i corner = container.minCornerBlockPos;
                //$$ this.draw.uniform3f(this.modelOffset, (float) (corner.x - camera.x), (float) (corner.y - camera.y), (float) (corner.z - camera.z));
                //$$ for (IDhApiVertexBufferWrapper wrapper : passBuffers(container, pass)) {
                    //$$ if (!(wrapper instanceof BlazeVertexBufferWrapper buffer) || !buffer.uploaded || buffer.vertexCount == 0) continue;
                    //$$ GpuBuffer vertices = ((AvelDhVertexBuffer) (Object) buffer).avel$vertices();
                    //$$ if (vertices == null || vertices.isClosed()) continue;
                    //$$ GpuBuffer indexBuffer = buffer.getIndexGpuBuffer();
                    //$$ if (indexBuffer != indexSource) {
                        //$$ indexSource = indexBuffer;
                        //$$ indices = executor.foreignBuffer(indexBuffer);
                    //$$ }
                    //$$ this.draw.drawIndexed(vertexInput(executor, buffer, vertices, vertexStride), indices, true, buffer.indexCount);
                //$$ }
            //$$ }
        //$$ } finally {
            //$$ endPass();
        //$$ }
    //$$ }
//$$
    //$$ private static IDhApiVertexBufferWrapper[] passBuffers(LodBufferContainer container, EDhApiTerrainRenderPass pass) {
        //$$ return switch (pass) {
            //$$ case OPAQUE -> container.getVboOpaqueWrappers();
            //$$ case OPAQUE_WITHOUT_SSAO -> container.getVboWithoutSsaoWrappers();
            //$$ case TRANSPARENT -> container.getVboTransparentWrappers();
        //$$ };
    //$$ }
//$$
    //$$ /** The pack shader reads only the leading position, color and data attributes; {@code vertexStride} skips the rest of DH's vertex. */
    //$$ private ChaosGpuVertexInput vertexInput(ChaosGpuExecutor executor, BlazeVertexBufferWrapper buffer, GpuBuffer source, int vertexStride) {
        //$$ LodVertexInput cached = this.vertexInputs.get(buffer);
        //$$ if (cached != null && cached.source() == source) return cached.input();
        //$$ ChaosGpuBuffer vertices = executor.foreignBuffer(source);
        //$$ ChaosGpuVertexInputDescriptor descriptor = ChaosGpuVertexInputDescriptor.create("distant horizons lod")
                //$$ .integers(POSITION_ATTRIBUTE, vertices, ATTRIBUTE_COMPONENTS, ChaosGpuAttributeType.UNSIGNED_SHORT, vertexStride, 0)
                //$$ .normalized(COLOR_ATTRIBUTE, vertices, ATTRIBUTE_COMPONENTS, ChaosGpuAttributeType.UNSIGNED_BYTE, vertexStride, COLOR_OFFSET)
                //$$ .integers(DATA_ATTRIBUTE, vertices, ATTRIBUTE_COMPONENTS, ChaosGpuAttributeType.UNSIGNED_BYTE, vertexStride, DATA_OFFSET);
        //$$ ChaosGpuVertexInput input = executor.createVertexInput(descriptor);
        //$$ if (cached != null) cached.input().close();
        //$$ this.vertexInputs.put(buffer, new LodVertexInput(source, input));
        //$$ return input;
    //$$ }
//$$
    //$$ private static ChaosGpuTexture blockAtlas() {
        //$$ BlazeTextureWrapper atlas = BlazeBlockTextureAtlas.INSTANCE.getTextureWrapper();
        //$$ return atlas.isEmpty() ? null : ChaosGpu.executor().foreignTexture(atlas.getTextureView(), atlas.getTextureSampler());
    //$$ }
//$$
    //$$ private record LodVertexInput(GpuBuffer source, ChaosGpuVertexInput input) {
    //$$ }
//$$
    //$$ private void resetFrameUploads() {
        //$$ this.claimedLayers = 0;
    //$$ }
    //#else
    private static final int VERTEX_BINDING = 0;
    /** Distant Horizons packs LODs without the offset attributes while {@link ShaderPackAccessor} reports a pack. */
    private static final int VERTEX_STRIDE = 16;
    //#endif

    //#if MC < 26.3
    /** Distant Horizons draws with any bound program without asking its {@code overrideThisFrame}, so the program stays bound only while a pack draws the LODs. */
    private void syncTerrainProgram(boolean isBound) {
        if (isBound == this.isTerrainProgramBound) return;
        this.isTerrainProgramBound = isBound;
        if (isBound) DhApi.overrides.bind(IDhApiShaderProgram.class, this.terrainProgram);
        else DhApi.overrides.unbind(IDhApiShaderProgram.class, this.terrainProgram);
    }

    private final class TerrainProgram implements IDhApiShaderProgram {
        private int vertexArray;
        private boolean hasVertexBinding;

        @Override
        public boolean overrideThisFrame() {
            return isTerrainProgramBound;
        }

        @Override
        public int getId() {
            return 0;
        }

        @Override
        public void free() {
            if (this.vertexArray == 0) return;
            GL30.glDeleteVertexArrays(this.vertexArray);
            this.vertexArray = 0;
        }

        @Override
        public void bind() {
            if (isVertexArrayBound) return;
            isVertexArrayBound = true;
            if (this.vertexArray == 0) this.vertexArray = createVertexArray();
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(this.vertexArray);
        }

        @Override
        public void unbind() {
            isVertexArrayBound = false;
            GlStateManager._glBindVertexArray(0);
        }

        @Override
        public void fillUniformData(DhApiRenderParam params) {
        }

        @Override
        public void setModelOffsetPos(DhApiVec3f modelPos) {
            if (draw != null) draw.uniform3f(modelOffset, modelPos.x, modelPos.y, modelPos.z);
        }

        @Override
        public void bindVertexBuffer(int buffer) {
            if (this.hasVertexBinding) {
                GL43.glBindVertexBuffer(VERTEX_BINDING, buffer, 0, VERTEX_STRIDE);
                return;
            }
            GL30.glVertexAttribIPointer(POSITION_ATTRIBUTE, ATTRIBUTE_COMPONENTS, GL11.GL_UNSIGNED_SHORT, VERTEX_STRIDE, 0);
            GL20.glVertexAttribPointer(COLOR_ATTRIBUTE, ATTRIBUTE_COMPONENTS, GL11.GL_UNSIGNED_BYTE, true, VERTEX_STRIDE, COLOR_OFFSET);
            GL30.glVertexAttribIPointer(DATA_ATTRIBUTE, ATTRIBUTE_COMPONENTS, GL11.GL_UNSIGNED_BYTE, VERTEX_STRIDE, DATA_OFFSET);
        }

        private int createVertexArray() {
            this.hasVertexBinding = GL.getCapabilities().OpenGL43;
            int array = GL30.glGenVertexArrays();
            GlStateManager._glBindVertexArray(array);
            GL20.glEnableVertexAttribArray(POSITION_ATTRIBUTE);
            GL20.glEnableVertexAttribArray(COLOR_ATTRIBUTE);
            GL20.glEnableVertexAttribArray(DATA_ATTRIBUTE);
            if (!this.hasVertexBinding) return array;
            GL43.glVertexAttribIFormat(POSITION_ATTRIBUTE, ATTRIBUTE_COMPONENTS, GL11.GL_UNSIGNED_SHORT, 0);
            GL43.glVertexAttribFormat(COLOR_ATTRIBUTE, ATTRIBUTE_COMPONENTS, GL11.GL_UNSIGNED_BYTE, true, COLOR_OFFSET);
            GL43.glVertexAttribIFormat(DATA_ATTRIBUTE, ATTRIBUTE_COMPONENTS, GL11.GL_UNSIGNED_BYTE, DATA_OFFSET);
            GL43.glVertexAttribBinding(POSITION_ATTRIBUTE, VERTEX_BINDING);
            GL43.glVertexAttribBinding(COLOR_ATTRIBUTE, VERTEX_BINDING);
            GL43.glVertexAttribBinding(DATA_ATTRIBUTE, VERTEX_BINDING);
            return array;
        }
    }
    //#endif
}
