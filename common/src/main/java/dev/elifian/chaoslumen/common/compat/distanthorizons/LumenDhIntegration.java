//#file-if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.distanthorizons;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogDrawMode;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiFramebuffer;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderCleanupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeApplyShaderRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent.EventParam;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeTextureClearEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import org.joml.Matrix4f;

public final class LumenDhIntegration {
    private static final LumenDhIntegration INSTANCE = new LumenDhIntegration();

    private final LumenDhShaderProgram shaderProgram = new LumenDhShaderProgram(this);
    private final LumenDhFramebuffer framebuffer = new LumenDhFramebuffer(this);
    private final Matrix4f modelView = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private EDhApiRenderPass renderPass;
    private boolean installed;
    private boolean overridesBound;
    private boolean override;

    private LumenDhIntegration() {
    }

    public static void initialize() {
        DhApi.events.bind(DhApiAfterDhInitEvent.class, new DhApiAfterDhInitEvent() {
            @Override
            public void afterDistantHorizonsInit(DhApiEventParam<Void> event) {
                INSTANCE.install();
            }
        });
        if (DhApi.overrides != null && DhApi.Delayed.configs != null
                && DhApi.Delayed.renderProxy != null) {
            INSTANCE.install();
        }
    }

    LumenRuntime runtime() {
        return LumenWorld.runtime();
    }

    LumenTerrainProgram program() {
        if (!shouldOverride()) {
            return null;
        }
        return runtime().distantTerrainProgram(this.renderPass == EDhApiRenderPass.TRANSPARENT);
    }
    boolean shouldOverride() {
        return this.override && LumenWorld.isActive() && Boolean.TRUE.equals(
                DhApi.Delayed.configs.graphics().renderingEnabled().getValue());
    }

    boolean isOpaquePass() {
        return this.renderPass == EDhApiRenderPass.OPAQUE;
    }

    void prepareFrame(DhApiRenderParam parameter) {
        copy(parameter.dhModelViewMatrix, this.modelView);
        copy(parameter.dhProjectionMatrix, this.projection);
        runtime().prepareDistantTerrain(this.modelView, this.projection, parameter.nearClipPlane,
                parameter.farClipPlane, parameter.farClipPlane);
    }

    private void install() {
        if (this.installed) {
            return;
        }
        this.installed = true;
        DhApi.Delayed.configs.graphics().renderingEnabled().addChangeListener(enabled -> {
            if (!enabled) {
                RenderSystem.recordRenderCall(this::disableOverride);
            }
        });
        bindEvents();
        ChaosLumen.LOGGER.info("Distant Horizons shader-pack integration installed");
    }

    private void bindEvents() {
        DhApi.events.bind(DhApiBeforeRenderSetupEvent.class, new DhApiBeforeRenderSetupEvent() {
            @Override
            public void beforeSetup(DhApiEventParam<DhApiRenderParam> event) {
                beginPass(event.value);
            }
        });
        DhApi.events.bind(DhApiBeforeRenderPassEvent.class, new DhApiBeforeRenderPassEvent() {
            @Override
            public void beforeRender(DhApiEventParam<DhApiRenderParam> event) {
                if (override) {
                    shaderProgram.bind();
                    shaderProgram.fillUniformData(event.value);
                }
            }
        });
        DhApi.events.bind(DhApiBeforeBufferRenderEvent.class, new DhApiBeforeBufferRenderEvent() {
            @Override
            public void beforeRender(DhApiEventParam<DhApiBeforeBufferRenderEvent.EventParam> event) {
                if (override) {
                    shaderProgram.bind();
                    shaderProgram.setModelOffsetPos(event.value.modelPos);
                }
            }
        });
        DhApi.events.bind(DhApiBeforeRenderCleanupEvent.class, new DhApiBeforeRenderCleanupEvent() {
            @Override
            public void beforeCleanup(DhApiEventParam<DhApiRenderParam> event) {
                if (override) {
                    shaderProgram.unbind();
                }
            }
        });
        DhApi.events.bind(DhApiBeforeTextureClearEvent.class, new DhApiBeforeTextureClearEvent() {
            @Override
            public void beforeClear(DhApiCancelableEventParam<DhApiRenderParam> event) {
                if (override) {
                    event.cancelEvent();
                }
            }
        });
        DhApi.events.bind(DhApiBeforeApplyShaderRenderEvent.class,
                new DhApiBeforeApplyShaderRenderEvent() {
                    @Override
                    public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
                        if (override) {
                            event.cancelEvent();
                        }
                    }
                });
        DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DhApiBeforeFogRenderEvent() {
            @Override
            public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
                if (override) {
                    event.cancelEvent();
                }
            }
        });
    }
    private void disableOverride() {
        setOverridesBound(false);
        this.shaderProgram.unbind();
        this.override = false;
        this.renderPass = null;
        DhApi.Delayed.renderProxy.setDeferTransparentRendering(false);
        DhApi.Delayed.configs.graphics().ambientOcclusion().enabled().clearValue();
        DhApi.Delayed.configs.graphics().fog().drawMode().clearValue();
    }


    private void beginPass(DhApiRenderParam parameter) {
        this.renderPass = parameter.renderPass;
        boolean unsupportedCombinedPass = this.renderPass == EDhApiRenderPass.OPAQUE_AND_TRANSPARENT;
        boolean translucent = this.renderPass == EDhApiRenderPass.TRANSPARENT;
        boolean lumenActive = LumenWorld.isActive() && Boolean.TRUE.equals(
                DhApi.Delayed.configs.graphics().renderingEnabled().getValue());
        LumenTerrainProgram selected = unsupportedCombinedPass || !lumenActive
                ? null : runtime().distantTerrainProgram(translucent);
        this.override = lumenActive && selected != null;
        DhApi.Delayed.renderProxy.setDeferTransparentRendering(lumenActive);
        setOverridesBound(this.override);
        if (this.override) {
            DhApi.Delayed.configs.graphics().ambientOcclusion().enabled().setValue(false, "ChaosLumen shader pack");
            DhApi.Delayed.configs.graphics().fog().drawMode().setValue(EDhApiFogDrawMode.FOG_DISABLED,
                    "ChaosLumen shader pack");
        } else {
            DhApi.Delayed.configs.graphics().ambientOcclusion().enabled().clearValue();
            DhApi.Delayed.configs.graphics().fog().drawMode().clearValue();
        }
    }
    private void setOverridesBound(boolean bound) {
        if (this.overridesBound == bound) {
            return;
        }
        this.overridesBound = bound;
        if (bound) {
            DhApi.overrides.bind(IDhApiFramebuffer.class, this.framebuffer);
        } else {
            DhApi.overrides.unbind(IDhApiFramebuffer.class, this.framebuffer);
        }
    }

    private static void copy(DhApiMat4f source, Matrix4f destination) {
        destination.setTransposed(source.getValuesAsArray());
    }
}
