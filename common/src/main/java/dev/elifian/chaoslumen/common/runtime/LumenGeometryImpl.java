package dev.elifian.chaoslumen.common.runtime;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometry;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometryDraw;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometryLayer;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometryShadow;
import dev.elifian.chaoslumen.common.api.geometry.LumenGeometrySource;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenAddonPrograms;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenPropertyKeys;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.pack.LumenShaderWarmup;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPipelineRuntime;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.world.LumenRuntime.TerrainLayer;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.hook.LumenFrameHooks;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL45;

public final class LumenGeometryImpl implements LumenGeometry {
    private final Map<String, LumenGeometrySource> sources = new ConcurrentHashMap<>();
    private final Map<String, String[]> scopeNames = new ConcurrentHashMap<>();
    private final Set<LumenTerrainProgram> failedPrograms = ConcurrentHashMap.newKeySet();
    private final Set<String> failedShadowCasters = ConcurrentHashMap.newKeySet();
    private final Draw draw = new Draw();
    private Matrix4fc shadowModelView;
    private Matrix4fc shadowProjection;

    @Override
    public void register(LumenGeometrySource source) {
        LumenVertexLayouts.registerAddon(source.format().name(), source.format().attributes(),
                source.format().declarations(), source.format().init());
        LumenAddonPrograms.register(source.opaqueProgram(), LumenProgramKind.GBUFFERS_TERRAIN,
                source.projectionUniform());
        LumenAddonPrograms.register(source.translucentProgram(), LumenProgramKind.GBUFFERS_WATER,
                source.projectionUniform());
        if (source.shadow() != null) {
            LumenAddonPrograms.register(source.shadow().program(), LumenProgramKind.SHADOW_SOLID, null);
            LumenPropertyKeys.registerAddonFlag(source.shadow().enabledFlag());
        }
        source.macros().forEach(LumenAddonPrograms::defineMacro);
        this.failedShadowCasters.remove(source.id());
        this.sources.put(source.id(), source);
        String[] names = new String[LumenGeometryLayer.values().length];
        for (LumenGeometryLayer layer : LumenGeometryLayer.values()) {
            names[layer.ordinal()] = "Geometry " + source.id() + " (" + layer.name().toLowerCase(Locale.ROOT) + ")";
        }
        this.scopeNames.put(source.id(), names);
    }

    public void collectCompilations(LumenProgramLibrary library, LumenShaderWarmup.Builder warmup) {
        for (LumenGeometrySource source : this.sources.values()) {
            LumenVertexLayout layout = LumenVertexLayouts.byName(source.format().name());
            addDraw(library, warmup, layout, source.opaqueProgram(), TerrainLayer.SOLID);
            addDraw(library, warmup, layout, source.translucentProgram(), TerrainLayer.TRANSLUCENT);
            if (source.shadow() != null && library.hasShadowPass()) {
                addDraw(library, warmup, layout, source.shadow().program(), TerrainLayer.SOLID);
            }
        }
    }

    private static void addDraw(LumenProgramLibrary library, LumenShaderWarmup.Builder warmup,
            LumenVertexLayout layout, String programName, TerrainLayer layer) {
        LumenProgram program = library.addonProgram(programName);
        if (program != null) {
            warmup.addDraw(program, layout, LumenProgramLibrary.terrainAlphaTest(program, layer).canDiscard());
        }
    }

    @Override
    public LumenGeometryDraw begin(String sourceId, LumenGeometryLayer layer) {
        LumenGeometrySource source = this.sources.get(sourceId);
        if (source == null || this.draw.pass != null
                || !(LumenWorld.runtime() instanceof LumenPipelineRuntime runtime)) {
            return null;
        }
        boolean isShadow = layer == LumenGeometryLayer.SHADOW;
        if (isShadow && source.shadow() == null) {
            return null;
        }
        boolean isOpaque = layer == LumenGeometryLayer.OPAQUE;
        String programName = isShadow ? source.shadow().program()
                : isOpaque ? source.opaqueProgram() : source.translucentProgram();
        LumenTerrainProgram program = runtime.addonProgram(programName,
                layer == LumenGeometryLayer.TRANSLUCENT ? TerrainLayer.TRANSLUCENT : TerrainLayer.SOLID, isShadow);
        if (program == null || this.failedPrograms.contains(program)) {
            return null;
        }
        String layout = source.format().name();
        LumenProfiler profiler = LumenRuntimeManager.get().profiler();
        int scope = profiler.begin(LumenProfileKind.EXTERNAL, this.scopeNames.get(sourceId)[layer.ordinal()]);
        if (isOpaque) {
            runtime.clearGeometryDepth(sourceId);
        }
        ChaosGpuRenderPass pass = ChaosGpu.executor().beginRenderPass("lumen " + sourceId);
        if (!isShadow) {
            runtime.drawIntoGeometryDepth(sourceId);
            runtime.markGeometryInScene(sourceId, programName);
        }
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        runtime.setBindingForeignGeometry(true, source.format().usesSurfaceDetail());
        try {
            program.bind(pass, layout);
        } catch (RuntimeException exception) {
            runtime.drawIntoGeometryDepth(null);
            pass.close();
            profiler.end(scope);
            this.failedPrograms.add(program);
            ChaosLumen.LOGGER.error("Pack program for {} {} failed to bind", sourceId, layer, exception);
            return null;
        } finally {
            runtime.setBindingForeignGeometry(false, false);
        }
        this.draw.open(runtime, sourceId, isOpaque, isShadow, program, pass, program.pipeline(layout), profiler,
                scope);
        return this.draw;
    }

    @Override
    public int depthTexture(String sourceId, boolean opaqueOnly) {
        if (!this.sources.containsKey(sourceId) || !(LumenWorld.runtime() instanceof LumenPipelineRuntime runtime)) {
            return 0;
        }
        return ChaosGlInterop.id(runtime.geometryDepth(sourceId, opaqueOnly));
    }

    public int sceneReach() {
        int reach = 0;
        for (LumenGeometrySource source : this.sources.values()) {
            reach = Math.max(reach, source.reach().getAsInt());
        }
        return reach;
    }

    public int shadowReach() {
        int reach = 0;
        for (LumenGeometrySource source : this.sources.values()) {
            if (source.shadow() != null) {
                reach = Math.max(reach, source.shadow().reach().getAsInt());
            }
        }
        return reach;
    }

    @Override
    public boolean shadowView(Matrix4f modelView, Matrix4f projection) {
        if (this.shadowModelView == null) {
            return false;
        }
        modelView.set(this.shadowModelView);
        projection.set(this.shadowProjection);
        return true;
    }

    public void drawShadowCasters(Matrix4fc modelView, Matrix4fc projection) {
        if (this.sources.isEmpty() || !(LumenWorld.runtime() instanceof LumenPipelineRuntime runtime)) {
            return;
        }
        this.shadowModelView = modelView;
        this.shadowProjection = projection;
        try {
            for (LumenGeometrySource source : this.sources.values()) {
                LumenGeometryShadow shadow = source.shadow();
                if (shadow == null || this.failedShadowCasters.contains(source.id())
                        || !runtime.packFlag(shadow.enabledFlag(), true)
                        || !runtime.hasAddonProgram(shadow.program())) {
                    continue;
                }
                try {
                    shadow.caster().run();
                } catch (RuntimeException exception) {
                    this.failedShadowCasters.add(source.id());
                    ChaosLumen.LOGGER.error("Shadow caster of {} failed and was disabled", source.id(), exception);
                } finally {
                    this.draw.close();
                }
            }
        } finally {
            this.shadowModelView = null;
            this.shadowProjection = null;
        }
    }

    @Override
    public boolean projection(float nearPlane, float farPlane, Matrix4f destination) {
        if (!LumenFrameHooks.isInFrame()) {
            return false;
        }
        Matrix4fc camera = LumenFrameHooks.frameInput().projection;
        destination.set(camera);
        float depthScale = (farPlane + nearPlane) / (farPlane - nearPlane);
        float depthOffset = -2.0f * farPlane * nearPlane / (farPlane - nearPlane);
        destination.m02(depthScale * camera.m03());
        destination.m12(depthScale * camera.m13());
        destination.m22(depthScale * camera.m23());
        destination.m32(depthScale * camera.m33() + depthOffset);
        return true;
    }

    @Override
    public boolean modelView(Matrix4f destination) {
        if (!LumenFrameHooks.isInFrame()) {
            return false;
        }
        destination.set(LumenFrameHooks.frameInput().modelView);
        return true;
    }

    private static final class Draw implements LumenGeometryDraw {
        private LumenPipelineRuntime runtime;
        private String sourceId;
        private boolean isOpaque;
        private boolean isShadow;
        private LumenTerrainProgram program;
        private ChaosGpuRenderPass pass;
        private ChaosGpuPipeline pipeline;
        private boolean isHostDepthSaved;
        private int hostClipOrigin;
        private int hostClipDepth;
        private int hostDepthFunc;
        private LumenProfiler profiler;
        private int scope;

        void open(LumenPipelineRuntime runtime, String sourceId, boolean isOpaque, boolean isShadow,
                LumenTerrainProgram program, ChaosGpuRenderPass pass, ChaosGpuPipeline pipeline, LumenProfiler profiler,
                int scope) {
            this.runtime = runtime;
            this.sourceId = sourceId;
            this.isOpaque = isOpaque;
            this.isShadow = isShadow;
            this.program = program;
            this.pass = pass;
            this.pipeline = pipeline;
            this.profiler = profiler;
            this.scope = scope;
        }

        @Override
        public void setMatrices(Matrix4fc modelView, Matrix4fc projection) {
            restore();
            this.program.setMatrices(modelView, projection);
            if (!this.isShadow) {
                this.runtime.setGeometryProjection(this.sourceId, projection);
            }
        }

        private void restore() {
            this.pass.restorePipeline();
            if (this.isHostDepthSaved) {
                return;
            }
            this.isHostDepthSaved = true;
            this.hostDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
            if (GL.getCapabilities().glClipControl != 0) {
                this.hostClipOrigin = GL11.glGetInteger(GL45.GL_CLIP_ORIGIN);
                this.hostClipDepth = GL11.glGetInteger(GL45.GL_CLIP_DEPTH_MODE);
                GL45.glClipControl(GL20.GL_LOWER_LEFT, GL45.GL_NEGATIVE_ONE_TO_ONE);
            }
            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
        }

        private void restoreHostDepth() {
            if (!this.isHostDepthSaved) {
                return;
            }
            this.isHostDepthSaved = false;
            GlStateManager._depthFunc(this.hostDepthFunc);
            if (GL.getCapabilities().glClipControl != 0) {
                GL45.glClipControl(this.hostClipOrigin, this.hostClipDepth);
            }
        }

        @Override
        public int uniform(String name) {
            return this.pipeline.uniform(name);
        }

        @Override
        public void uniform1f(int location, float value) {
            restore();
            if (location >= 0) {
                this.pass.uniformFloat(location, value);
            }
        }

        @Override
        public void uniform3f(int location, float x, float y, float z) {
            restore();
            if (location >= 0) {
                this.pass.uniformFloat3(location, x, y, z);
            }
        }

        @Override
        public void uniform4f(int location, float x, float y, float z, float w) {
            restore();
            if (location >= 0) {
                this.pass.uniformFloat4(location, x, y, z, w);
            }
        }

        @Override
        public void uniform1i(int location, int value) {
            restore();
            if (location >= 0) {
                this.pass.uniformInt(location, value);
            }
        }

        @Override
        public void uniformMatrix4(int location, Matrix4fc matrix) {
            restore();
            if (location >= 0) {
                this.pass.uniformMatrix4(location, matrix);
            }
        }

        @Override
        public void close() {
            ChaosGpuRenderPass openPass = this.pass;
            if (openPass == null) {
                return;
            }
            this.pass = null;
            try {
                this.program.unbind();
            } finally {
                restoreHostDepth();
                openPass.close();
                this.runtime.drawIntoGeometryDepth(null);
                if (this.isOpaque) {
                    this.runtime.copyGeometryOpaqueDepth(this.sourceId);
                }
                this.runtime = null;
                this.program = null;
                this.pipeline = null;
                this.profiler.end(this.scope);
                this.profiler = null;
            }
        }
    }
}
