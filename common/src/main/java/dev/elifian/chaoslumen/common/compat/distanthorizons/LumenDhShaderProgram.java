//#file-if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.distanthorizons;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.world.LumenRuntime;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;

final class LumenDhShaderProgram implements IDhApiShaderProgram {

    private final LumenDhIntegration integration;
    private boolean bound;
    private LumenTerrainProgram program;

    LumenDhShaderProgram(LumenDhIntegration integration) {
        this.integration = integration;
    }

    @Override
    public boolean overrideThisFrame() {
        return this.integration.shouldOverride();
    }

    @Override
    public int getId() {
        LumenTerrainProgram active = this.integration.program();
        return active == null ? 0 : ChaosGlInterop.id(active.pipeline(LumenVertexLayouts.DISTANT_HORIZONS_LAYOUT_NAME));
    }

    @Override
    public void free() {
        release();
    }

    @Override
    public void bind() {
        if (!this.bound) {
            this.program = this.integration.program();
            if (this.program == null) {
                return;
            }
            this.integration.runtime().beginDistantTerrain(this.integration.isOpaquePass());
        }
        this.bound = true;
        try (ChaosGpuRenderPass pass = ChaosGpu.executor().beginRenderPass("chaoslumen distant terrain")) {
            pass.retainRenderTarget();
            this.program.bind(pass, LumenVertexLayouts.DISTANT_HORIZONS_LAYOUT_NAME);
        } catch (RuntimeException exception) {
            release();
            throw exception;
        }
    }

    @Override
    public void unbind() {
        release();
    }

    @Override
    public void fillUniformData(DhApiRenderParam parameter) {
        this.integration.prepareFrame(parameter);
    }

    @Override
    public void setModelOffsetPos(DhApiVec3f position) {
        this.integration.runtime().setDistantModelOffset(position.x, position.y, position.z);
    }

    @Override
    public void bindVertexBuffer(int vertexBuffer) {
    }

    private void release() {
        if (!this.bound) {
            return;
        }
        this.bound = false;
        this.program.unbind();
        this.integration.runtime().endDistantTerrain(this.integration.isOpaquePass());
        this.program = null;
    }
}
