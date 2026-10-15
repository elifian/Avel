package dev.elifian.chaoslumen.common.compat.distanthorizons;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeApplyShaderRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeDeferredRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderCleanupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeTextureClearEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import com.seibel.distanthorizons.core.api.internal.ClientApi;
import com.seibel.distanthorizons.core.api.internal.rendering.DhRenderState;
import com.seibel.distanthorizons.core.dependencyInjection.ModAccessorInjector;
import com.seibel.distanthorizons.core.render.RenderParams;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import com.seibel.distanthorizons.core.wrapperInterfaces.modAccessor.IIrisAccessor;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.event.LumenListener;
import dev.elifian.chaoslumen.common.api.pack.LumenPackInfo;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometry;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometryDraw;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometryLayer;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometryShadow;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometrySource;
import dev.elifian.chaoslumen.common.api.geometry.LumenVertexFormat;
import dev.elifian.chaoslumen.common.api.shader.LumenUniformProvider;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.config.LumenSetting;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;

public final class LumenDhIntegration {
    private static final String SOURCE_ID = "distanthorizons";
    private static final String MODEL_OFFSET = "lumen_dhModelOffset";
    private static final int BLOCKS_PER_CHUNK = 16;

    private static final LumenVertexFormat FORMAT = new LumenVertexFormat("distant_horizons",
            List.of("uvec4 lumen_dhPosition", "vec4 lumen_dhColor", "uvec4 lumen_dhData"),
            LumenShaderResources.load("compat/distant_horizons/vertex_declarations.glsl"),
            LumenShaderResources.load("compat/distant_horizons/vertex_init.glsl"), true);
    private static final List<Block> MATERIAL_BLOCKS = List.of(Blocks.STONE, Blocks.OAK_LEAVES, Blocks.STONE,
            Blocks.OAK_LOG, Blocks.IRON_BLOCK, Blocks.DIRT, Blocks.LAVA, Blocks.DEEPSLATE, Blocks.SNOW_BLOCK,
            Blocks.SAND,
            Blocks.TERRACOTTA, Blocks.NETHERRACK, Blocks.WATER, Blocks.GRASS_BLOCK, Blocks.AIR, Blocks.GLOWSTONE);
    private static final String[] MATERIAL_BLOCK_UNIFORMS = IntStream.range(0, MATERIAL_BLOCKS.size())
            .mapToObj("lumen_dhMaterialBlocks[%d]"::formatted).toArray(String[]::new);
    private static final Map<String, String> MACROS = Map.ofEntries(
            Map.entry("DISTANT_HORIZONS", ""),
            Map.entry("DH_BLOCK_UNKNOWN", "0"), Map.entry("DH_BLOCK_LEAVES", "1"),
            Map.entry("DH_BLOCK_STONE", "2"), Map.entry("DH_BLOCK_WOOD", "3"), Map.entry("DH_BLOCK_METAL", "4"),
            Map.entry("DH_BLOCK_DIRT", "5"), Map.entry("DH_BLOCK_LAVA", "6"), Map.entry("DH_BLOCK_DEEPSLATE", "7"),
            Map.entry("DH_BLOCK_SNOW", "8"), Map.entry("DH_BLOCK_SAND", "9"), Map.entry("DH_BLOCK_TERRACOTTA", "10"),
            Map.entry("DH_BLOCK_NETHER_STONE", "11"), Map.entry("DH_BLOCK_WATER", "12"),
            Map.entry("DH_BLOCK_GRASS", "13"), Map.entry("DH_BLOCK_AIR", "14"),
            Map.entry("DH_BLOCK_ILLUMINATED", "15"));
    private static final float AUTO_OVERDRAW_PREVENTION = -1.0f;

    private final LumenApi api;
    private final LumenGeometry geometry;
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();
    private final Matrix4f projectionInverse = new Matrix4f();
    private final Matrix4f shadowModelView = new Matrix4f();
    private final Matrix4f shadowProjection = new Matrix4f();
    private final DhMat4f dhShadowModelView = new DhMat4f();
    private final DhMat4f dhShadowProjection = new DhMat4f();
    private final LumenDhShadowFrustum shadowFrustum = new LumenDhShadowFrustum();
    private float nearPlane = 0.1f;
    private float farPlane = 1.0f;
    private boolean isPackActive;
    private boolean isNativePack;
    private float overdrawPrevention = AUTO_OVERDRAW_PREVENTION;
    private boolean isDrawingShadow;
    private LumenGeometryDraw draw;
    private int modelOffset = -1;
    private boolean isRenderListFromShadow;
    private static LumenDhIntegration instance;

    private LumenDhIntegration(LumenApi api) {
        this.api = api;
        this.geometry = api.geometry();
    }

    public static void register(LumenApi api) {
        LumenDhIntegration integration = new LumenDhIntegration(api);
        instance = integration;
        api.geometry().register(new LumenGeometrySource(SOURCE_ID, FORMAT, "dh_terrain", "dh_water",
                "dhProjection", LumenDhIntegration::renderDistance,
                new LumenGeometryShadow("dh_shadow", "dhShadow.enabled", integration::drawShadow,
                LumenDhIntegration::shadowRenderDistance), MACROS));
        api.registerUniformProvider(integration.new Uniforms());
        ModAccessorInjector.INSTANCE.bind(IIrisAccessor.class, integration.new ShaderPackAccessor());
        DhApi.events.bind(DhApiAfterDhInitEvent.class, new DhApiAfterDhInitEvent() {
            @Override
            public void afterDistantHorizonsInit(DhApiEventParam<Void> event) {
                integration.bindRenderEvents();
                api.registerListener(new LumenListener() {
                    @Override
                    public void frameBegin(float partialTick) {
                        integration.syncPackState();
                    }

                    @Override
                    public void packLoaded(LumenPackInfo pack, boolean isReload) {
                        integration.isNativePack = pack.isNative();
                    }

                    @Override
                    public void packUnloaded(LumenPackInfo pack) {
                        integration.isNativePack = false;
                    }
                });
            }
        });
    }

    public static void renderListBuilt() {
        if (instance != null) {
            instance.isRenderListFromShadow = instance.isDrawingShadow;
        }
    }

    public static void beforeDeferredPass(RenderParams params) {
        if (instance != null && instance.isRenderListFromShadow) {
            params.renderBufferHandler.buildRenderList(params);
            instance.isRenderListFromShadow = false;
        }
    }

    private static int renderDistance() {
        if (DhApi.Delayed.configs == null
                || !Boolean.TRUE.equals(DhApi.Delayed.configs.graphics().renderingEnabled().getValue())) {
            return 0;
        }
        return DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue() * BLOCKS_PER_CHUNK;
    }

    private static int shadowRenderDistance() {
        return setting(LumenConfig.DISTANT_HORIZONS_SHADOWS) ? renderDistance() : 0;
    }

    private static boolean setting(LumenSetting<Boolean> setting) {
        return LumenRuntimeManager.get().setting(setting);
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
        DhApi.events.bind(DhApiBeforeBufferRenderEvent.class, new DhApiBeforeBufferRenderEvent() {
            @Override
            public void beforeRender(DhApiEventParam<EventParam> event) {
                beforeBuffer(event.value.modelPos);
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
        DhApi.events.bind(DhApiBeforeDeferredRenderEvent.class, new DhApiBeforeDeferredRenderEvent() {
            @Override
            public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
                if (isPackActive && !setting(LumenConfig.DISTANT_HORIZONS_TRANSLUCENT)) {
                    event.cancelEvent();
                }
            }
        });
    }

    private void beginFrame(DhApiRenderParam params) {
        this.nearPlane = params.nearClipPlane;
        this.farPlane = params.farClipPlane;
        syncPackState();
    }

    private void syncPackState() {
        boolean isActive = this.api.isActive();
        syncOverdrawPrevention(isActive && this.isNativePack);
        if (isActive == this.isPackActive) {
            return;
        }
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
        float wanted = drawsNativePack && config.getTrueValue() < 0.0f
                ? vanillaOverdrawPrevention(Minecraft.getInstance().options.getEffectiveRenderDistance())
                : AUTO_OVERDRAW_PREVENTION;
        if (wanted == this.overdrawPrevention) {
            return;
        }
        this.overdrawPrevention = wanted;
        if (wanted == AUTO_OVERDRAW_PREVENTION) {
            config.clearValue();
        } else {
            config.setValue(wanted);
        }
    }

    private static float vanillaOverdrawPrevention(int renderDistance) {
        if (renderDistance <= 2) {
            return 0.2f;
        }
        if (renderDistance <= 4) {
            return 0.3f;
        }
        if (renderDistance <= 6) {
            return 0.6f;
        }
        return renderDistance <= 10 ? 0.8f : 0.9f;
    }

    private void beginPass(EDhApiRenderPass pass) {
        endPass();
        if (!this.isPackActive || pass == EDhApiRenderPass.OPAQUE_AND_TRANSPARENT) {
            return;
        }
        if (this.isDrawingShadow) {
            if (pass == EDhApiRenderPass.OPAQUE && this.geometry.shadowView(this.shadowModelView,
                    this.shadowProjection)) {
                open(LumenGeometryLayer.SHADOW, this.shadowModelView, this.shadowProjection);
            }
            return;
        }
        if (this.geometry.modelView(this.modelView)
                && this.geometry.projection(this.nearPlane, this.farPlane, this.projection)) {
            open(pass == EDhApiRenderPass.OPAQUE ? LumenGeometryLayer.OPAQUE : LumenGeometryLayer.TRANSLUCENT,
                    this.modelView, this.projection);
        }
    }

    private void open(LumenGeometryLayer layer, Matrix4f modelView, Matrix4f projection) {
        this.draw = this.geometry.begin(SOURCE_ID, layer);
        if (this.draw != null) {
            this.draw.setMatrices(modelView, projection);
            this.modelOffset = this.draw.uniform(MODEL_OFFSET);
            for (int material = 0; material < MATERIAL_BLOCKS.size(); material++) {
                this.draw.uniform1f(this.draw.uniform(MATERIAL_BLOCK_UNIFORMS[material]),
                        this.api.materials().blockId(MATERIAL_BLOCKS.get(material)));
            }
        }
    }

    private void drawShadow() {
        DhRenderState state = ClientApi.RENDER_STATE;
        if (!this.isPackActive || !setting(LumenConfig.DISTANT_HORIZONS_SHADOWS)
                || state.unableToRenderBecause() != null
                || !this.geometry.shadowView(this.shadowModelView, this.shadowProjection)) {
            return;
        }
        DhMat4f cameraModelView = state.mcModelViewMatrix;
        DhMat4f cameraProjection = state.mcProjectionMatrix;
        this.dhShadowModelView.set(this.shadowModelView);
        this.dhShadowProjection.set(this.shadowProjection);
        Minecraft minecraft = Minecraft.getInstance();
        this.shadowFrustum.set(this.shadowModelView, this.shadowProjection,
                minecraft.gameRenderer.getMainCamera().getPosition(),
                minecraft.options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK);
        state.mcModelViewMatrix = this.dhShadowModelView;
        state.mcProjectionMatrix = this.dhShadowProjection;
        DhApi.overrides.bind(IDhApiCullingFrustum.class, this.shadowFrustum);
        this.isDrawingShadow = true;
        try {
            ClientApi.INSTANCE.renderLods();
        } finally {
            this.isDrawingShadow = false;
            endPass();
            DhApi.overrides.unbind(IDhApiCullingFrustum.class, this.shadowFrustum);
            state.mcModelViewMatrix = cameraModelView;
            state.mcProjectionMatrix = cameraProjection;
        }
    }

    private void beforeBuffer(DhApiVec3f modelPos) {
        if (this.draw != null) {
            this.draw.uniform3f(this.modelOffset, modelPos.x, modelPos.y, modelPos.z);
        }
    }

    private void endPass() {
        if (this.draw != null) {
            this.draw.close();
            this.draw = null;
        }
    }

    private void cancelWhilePackActive(DhApiCancelableEventParam<?> event) {
        if (this.isPackActive) {
            event.cancelEvent();
        }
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

    private final class Uniforms implements LumenUniformProvider {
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
        }

        @Override
        public void update(Writer writer, float partialTick) {
            Matrix4f current = LumenDhIntegration.this.projection;
            LumenDhIntegration.this.previousProjection.set(current);
            if (DhApi.Delayed.configs == null || !geometry.projection(nearPlane, farPlane, current)) {
                return;
            }
            writer.mat4("dhProjection", current);
            writer.mat4("dhProjectionInverse", projectionInverse.set(current).invert());
            writer.mat4("dhPreviousProjection", previousProjection);
            writer.floatValue("dhNearPlane", nearPlane);
            writer.floatValue("dhFarPlane", farPlane);
            writer.intValue("dhRenderDistance",
                    DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue() * BLOCKS_PER_CHUNK);
            int depth = geometry.depthTexture(SOURCE_ID, false);
            writer.sampler("dhDepthTex", depth);
            writer.sampler("dhDepthTex0", depth);
            writer.sampler("dhDepthTex1", geometry.depthTexture(SOURCE_ID, true));
        }
    }
}
