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
import com.seibel.distanthorizons.core.render.RenderParams;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import com.seibel.distanthorizons.core.wrapperInterfaces.modAccessor.IIrisAccessor;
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
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.frame.AvelVanillaFade;
import dev.elifian.avel.common.runtime.pass.AvelPipelineRuntime;
import dev.elifian.avel.common.world.AvelWorld;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.buffers.GpuBuffer;
//$$ import com.seibel.distanthorizons.common.render.blaze.wrappers.buffer.BlazeVertexBufferWrapper;
//$$ import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.BlazeBlockTextureAtlas;
//$$ import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.BlazeTextureWrapper;
//$$ import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer;
//$$ import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos;
//$$ import com.seibel.distanthorizons.core.util.math.DhVec3d;
//$$ import com.seibel.distanthorizons.core.util.objects.SortedArraySet;
//$$ import com.seibel.distanthorizons.core.wrapperInterfaces.render.objects.IVertexBufferWrapper;
//$$ import dev.elifian.avel.common.world.AvelWorldPhase;
//$$ import dev.elifian.avel.common.world.hook.AvelPhaseHooks;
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
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL;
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
    private static final int VERTEX_STRIDE = 16;
    private static final float NEAR_PLANE_RATIO = 0.2f;
    private static final float MIN_NEAR_PLANE = 0.05f;
    private static final int POSITION_ATTRIBUTE = 0;
    private static final int COLOR_ATTRIBUTE = 1;
    private static final int DATA_ATTRIBUTE = 2;
    private static final int ATTRIBUTE_COMPONENTS = 4;
    private static final int COLOR_OFFSET = 8;
    private static final int DATA_OFFSET = 12;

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
    private boolean isDrawUnavailable;
    private boolean isVertexArrayBound;
    private boolean isRenderListFromShadow;
    private static AvelDhIntegration instance;

    private AvelDhIntegration(AvelApi api) {
        this.api = api;
        this.geometry = api.geometry();
    }

    public static void register(AvelApi api) {
        AvelDhIntegration integration = new AvelDhIntegration(api);
        instance = integration;
        api.geometry().register(new AvelGeometrySource(SOURCE_ID, FORMAT, AvelDistantHorizonsPrograms.TERRAIN, AvelDistantHorizonsPrograms.WATER, "dhProjection", AvelDhIntegration::renderDistance, new AvelGeometryShadow(AvelDistantHorizonsPrograms.SHADOW, AvelDistantHorizonsPrograms.SHADOW_FLAG, integration::drawShadow, AvelDhIntegration::shadowRenderDistance), AvelDistantHorizonsPrograms.MACROS));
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
                        integration.isDrawUnavailable = false;
                    }

                    @Override
                    public void packUnloaded(AvelPackInfo pack) {
                        integration.isNativePack = false;
                    }
                });
            }
        });
    }

    public static void renderListBuilt() {
        if (instance != null) instance.isRenderListFromShadow = instance.isDrawingShadow;
    }

    public static boolean isPackRendering() {
        return instance != null && instance.isPackActive;
    }

    public static void beforeDeferredPass(RenderParams params) {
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
        //#if MC < 26.3
        DhApi.overrides.bind(IDhApiShaderProgram.class, new TerrainProgram());
        //#endif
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
        return AvelWorld.runtime() instanceof AvelPipelineRuntime runtime ? runtime.nearestUnmeshedColumn() : Float.POSITIVE_INFINITY;
    }

    private void syncPackState() {
        boolean isActive = this.api.isActive();
        syncOverdrawPrevention(isActive && this.isNativePack);
        syncTransparency(isActive && !setting(AvelConfig.DISTANT_HORIZONS_TRANSLUCENT));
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
        if (this.draw == null) {
            this.isDrawUnavailable = true;
            return;
        }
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
            declarations.mat4("dhProjection");
            declarations.mat4("dhProjectionInverse");
            declarations.mat4("dhPreviousProjection");
            declarations.floatValue("dhNearPlane");
            declarations.floatValue("dhFarPlane");
            declarations.intValue("dhRenderDistance");
            declarations.sampler2D("dhDepthTex");
            declarations.sampler2D("dhDepthTex0");
            declarations.sampler2D("dhDepthTex1");
            declarations.sampler2D("avel_dhBlockAtlas");
        }

        @Override
        public void update(Writer writer, float partialTick) {
            Matrix4f current = AvelDhIntegration.this.projection;
            AvelDhIntegration.this.previousProjection.set(current);
            if (DhApi.Delayed.configs == null || !geometry.projection(nearPlane, farPlane, current)) return;
            writer.mat4("dhProjection", current);
            writer.mat4("dhProjectionInverse", projectionInverse.set(current).invert());
            writer.mat4("dhPreviousProjection", previousProjection);
            writer.floatValue("dhNearPlane", nearPlane);
            writer.floatValue("dhFarPlane", farPlane);
            writer.intValue("dhRenderDistance", DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue() * BLOCKS_PER_CHUNK);
            var depth = geometry.depthTexture(SOURCE_ID, false);
            writer.sampler("dhDepthTex", depth);
            writer.sampler("dhDepthTex0", depth);
            writer.sampler("dhDepthTex1", geometry.depthTexture(SOURCE_ID, true));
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
        //$$ AvelPhaseHooks.enterPhase(AvelWorldPhase.TERRAIN_OPAQUE);
        //$$ return true;
    //$$ }
//$$
    //$$ /** Draws the LOD buffers with the pack program in place of DH's own terrain renderer; false leaves the pass to DH. */
    //$$ public static boolean drawTerrain(RenderParams params, boolean isOpaquePass, SortedArraySet<LodBufferContainer> containers) {
        //$$ if (instance == null || !instance.isPackActive) return false;
        //$$ instance.drawContainers(params.exactCameraPosition, isOpaquePass, containers);
        //$$ return true;
    //$$ }
//$$
    //$$ private boolean claimLayer(int layer, AvelWorldPhase phase) {
        //$$ if ((this.claimedLayers & layer) != 0 || (layer == DEFERRED_LAYER && (this.claimedLayers & OPAQUE_LAYER) == 0)) return false;
        //$$ if (!(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime) || !runtime.isDrawingGbuffers(phase)) return false;
        //$$ this.claimedLayers |= layer;
        //$$ return true;
    //$$ }
//$$
    //$$ private void drawContainers(DhVec3d camera, boolean isOpaquePass, SortedArraySet<LodBufferContainer> containers) {
        //$$ beginPass(isOpaquePass ? EDhApiRenderPass.OPAQUE : EDhApiRenderPass.TRANSPARENT);
        //$$ if (this.draw == null) return;
        //$$ try {
            //$$ ChaosGpuExecutor executor = ChaosGpu.executor();
            //$$ GpuBuffer indexSource = null;
            //$$ ChaosGpuBuffer indices = null;
            //$$ for (int index = 0; index < containers.size(); index++) {
                //$$ LodBufferContainer container = containers.get(index);
                //$$ DhBlockPos corner = container.minCornerBlockPos;
                //$$ this.draw.uniform3f(this.modelOffset, (float) (corner.getX() - camera.x), (float) (corner.getY() - camera.y), (float) (corner.getZ() - camera.z));
                //$$ for (IVertexBufferWrapper wrapper : isOpaquePass ? container.vboOpaqueWrappers : container.vboTransparentWrappers) {
                    //$$ if (!(wrapper instanceof BlazeVertexBufferWrapper buffer) || !buffer.uploaded || buffer.vertexCount == 0 || buffer.vertexGpuBuffer.isClosed()) continue;
                    //$$ GpuBuffer indexBuffer = buffer.getIndexGpuBuffer();
                    //$$ if (indexBuffer != indexSource) {
                        //$$ indexSource = indexBuffer;
                        //$$ indices = executor.foreignBuffer(indexBuffer);
                    //$$ }
                    //$$ this.draw.drawIndexed(vertexInput(executor, buffer), indices, true, buffer.indexCount);
                //$$ }
            //$$ }
        //$$ } finally {
            //$$ endPass();
        //$$ }
    //$$ }
//$$
    //$$ private ChaosGpuVertexInput vertexInput(ChaosGpuExecutor executor, BlazeVertexBufferWrapper buffer) {
        //$$ LodVertexInput cached = this.vertexInputs.get(buffer);
        //$$ if (cached != null && cached.source() == buffer.vertexGpuBuffer) return cached.input();
        //$$ ChaosGpuBuffer vertices = executor.foreignBuffer(buffer.vertexGpuBuffer);
        //$$ ChaosGpuVertexInputDescriptor descriptor = ChaosGpuVertexInputDescriptor.create("distant horizons lod")
                //$$ .integers(POSITION_ATTRIBUTE, vertices, ATTRIBUTE_COMPONENTS, ChaosGpuAttributeType.UNSIGNED_SHORT, VERTEX_STRIDE, 0)
                //$$ .normalized(COLOR_ATTRIBUTE, vertices, ATTRIBUTE_COMPONENTS, ChaosGpuAttributeType.UNSIGNED_BYTE, VERTEX_STRIDE, COLOR_OFFSET)
                //$$ .integers(DATA_ATTRIBUTE, vertices, ATTRIBUTE_COMPONENTS, ChaosGpuAttributeType.UNSIGNED_BYTE, VERTEX_STRIDE, DATA_OFFSET);
        //$$ ChaosGpuVertexInput input = executor.createVertexInput(descriptor);
        //$$ if (cached != null) cached.input().close();
        //$$ this.vertexInputs.put(buffer, new LodVertexInput(buffer.vertexGpuBuffer, input));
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
        //$$ BlazeBlockTextureAtlas.INSTANCE.uploadPendingTiles();
    //$$ }
    //#else
    private static final int VERTEX_BINDING = 0;
    //#endif

    //#if MC < 26.3
    private final class TerrainProgram implements IDhApiShaderProgram {
        private int vertexArray;
        private boolean hasVertexBinding;

        @Override
        public boolean overrideThisFrame() {
            return isPackActive && !isDrawUnavailable;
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
