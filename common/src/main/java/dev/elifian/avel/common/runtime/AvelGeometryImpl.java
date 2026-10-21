package dev.elifian.avel.common.runtime;

//#if MC < 26.3
import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.avel.common.Avel;
//#endif
import dev.elifian.avel.common.api.geometry.AvelGeometry;
import dev.elifian.avel.common.api.geometry.AvelGeometryDraw;
import dev.elifian.avel.common.api.geometry.AvelGeometryLayer;
//#if MC < 26.3
import dev.elifian.avel.common.api.geometry.AvelGeometryShadow;
//#endif
import dev.elifian.avel.common.api.geometry.AvelGeometrySource;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelAddonPrograms;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPropertyKeys;
//#if MC < 26.3
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
//#endif
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pass.AvelPipelineRuntime;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.world.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.hook.AvelFrameHooks;
//#if MC < 26.3
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif
import java.util.Locale;
import java.util.Map;
//#if MC < 26.3
import java.util.Set;
//#endif
import java.util.concurrent.ConcurrentHashMap;
//#if MC < 26.3
import net.minecraft.client.Minecraft;
//#endif
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
//#if MC < 26.3
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL45;
//#endif

public final class AvelGeometryImpl implements AvelGeometry {
    private final Map<String, AvelGeometrySource> sources = new ConcurrentHashMap<>();
    private final Map<String, String[]> scopeNames = new ConcurrentHashMap<>();
    //#if MC < 26.3
    private final Set<AvelTerrainProgram> failedPrograms = ConcurrentHashMap.newKeySet();
    private final Set<String> failedShadowCasters = ConcurrentHashMap.newKeySet();
    private final Draw draw = new Draw();
    //#endif
    private Matrix4fc shadowModelView;
    private Matrix4fc shadowProjection;

    @Override
    public void register(AvelGeometrySource source) {
        AvelVertexLayouts.registerAddon(source.format().name(), source.format().attributes(), source.format().declarations(), source.format().init());
        AvelAddonPrograms.register(source.opaqueProgram(), AvelProgramKind.GBUFFERS_TERRAIN, source.projectionUniform());
        AvelAddonPrograms.register(source.translucentProgram(), AvelProgramKind.GBUFFERS_WATER, source.projectionUniform());
        if (source.shadow() != null) {
            AvelAddonPrograms.register(source.shadow().program(), AvelProgramKind.SHADOW_SOLID, null);
            AvelPropertyKeys.registerAddonFlag(source.shadow().enabledFlag());
        }
        source.macros().forEach(AvelAddonPrograms::defineMacro);
        //#if MC < 26.3
        this.failedShadowCasters.remove(source.id());
        //#endif
        this.sources.put(source.id(), source);
        String[] names = new String[AvelGeometryLayer.values().length];
        for (AvelGeometryLayer layer : AvelGeometryLayer.values()) {
            names[layer.ordinal()] = "Geometry " + source.id() + " (" + layer.name().toLowerCase(Locale.ROOT) + ")";
        }
        this.scopeNames.put(source.id(), names);
    }

    public void collectCompilations(AvelProgramLibrary library, AvelShaderWarmup.Builder warmup) {
        for (AvelGeometrySource source : this.sources.values()) {
            AvelVertexLayout layout = AvelVertexLayouts.byName(source.format().name());
            addDraw(library, warmup, layout, source.opaqueProgram(), TerrainLayer.SOLID);
            addDraw(library, warmup, layout, source.translucentProgram(), TerrainLayer.TRANSLUCENT);
            if (source.shadow() != null && library.hasShadowPass()) {
                addDraw(library, warmup, layout, source.shadow().program(), TerrainLayer.SOLID);
            }
        }
    }

    private static void addDraw(AvelProgramLibrary library, AvelShaderWarmup.Builder warmup, AvelVertexLayout layout, String programName, TerrainLayer layer) {
        AvelProgram program = library.addonProgram(programName);
        if (program != null) {
            warmup.addDraw(program, layout, AvelProgramLibrary.terrainAlphaTest(program, layer).canDiscard());
        }
    }

    @Override
    public AvelGeometryDraw begin(String sourceId, AvelGeometryLayer layer) {
        //#if MC >= 26.3
        //$$ return null;
        //#else
        AvelGeometrySource source = this.sources.get(sourceId);
        if (source == null || this.draw.pass != null || !(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime)) {
            return null;
        }
        boolean isShadow = layer == AvelGeometryLayer.SHADOW;
        if (isShadow && source.shadow() == null) return null;
        boolean isOpaque = layer == AvelGeometryLayer.OPAQUE;
        String programName = isShadow ? source.shadow().program() : isOpaque ? source.opaqueProgram() : source.translucentProgram();
        TerrainLayer terrainLayer = layer == AvelGeometryLayer.TRANSLUCENT ? TerrainLayer.TRANSLUCENT : TerrainLayer.SOLID;
        AvelTerrainProgram program = runtime.addonProgram(programName, terrainLayer, isShadow);
        if (program == null || this.failedPrograms.contains(program)) return null;
        String layout = source.format().name();
        AvelProfiler profiler = AvelRuntimeManager.get().profiler();
        int scope = profiler.begin(AvelProfileKind.EXTERNAL, this.scopeNames.get(sourceId)[layer.ordinal()]);
        if (isOpaque) runtime.clearGeometryDepth(sourceId);
        ChaosGpuRenderPass pass = ChaosGpu.executor().beginRenderPass("avel " + sourceId);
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
            Avel.LOGGER.error("Pack program for {} {} failed to bind", sourceId, layer, exception);
            return null;
        } finally {
            runtime.setBindingForeignGeometry(false, false);
        }
        this.draw.open(runtime, sourceId, isOpaque, isShadow, program, pass, program.pipeline(layout), profiler, scope);
        return this.draw;
        //#endif
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public ChaosGpuTexture depthTexture(String sourceId, boolean opaqueOnly) {
        //$$ if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime)) {
            //$$ return null;
        //$$ }
        //$$ return runtime.geometryDepth(sourceId, opaqueOnly);
    //$$ }
    //#else
    @Override
    public int depthTexture(String sourceId, boolean opaqueOnly) {
        if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime)) {
            return 0;
        }
        return ChaosGlInterop.id(runtime.geometryDepth(sourceId, opaqueOnly));
    }
    //#endif

    public int sceneReach() {
        int reach = 0;
        for (AvelGeometrySource source : this.sources.values()) reach = Math.max(reach, source.reach().getAsInt());
        return reach;
    }

    public int shadowReach() {
        int reach = 0;
        for (AvelGeometrySource source : this.sources.values()) {
            if (source.shadow() != null) reach = Math.max(reach, source.shadow().reach().getAsInt());
        }
        return reach;
    }

    @Override
    public boolean shadowView(Matrix4f modelView, Matrix4f projection) {
        if (this.shadowModelView == null) return false;
        modelView.set(this.shadowModelView);
        projection.set(this.shadowProjection);
        return true;
    }

    //#if MC < 26.3
    public void drawShadowCasters(Matrix4fc modelView, Matrix4fc projection) {
        if (this.sources.isEmpty() || !(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime)) return;
        this.shadowModelView = modelView;
        this.shadowProjection = projection;
        try {
            for (AvelGeometrySource source : this.sources.values()) {
                AvelGeometryShadow shadow = source.shadow();
                if (shadow == null || this.failedShadowCasters.contains(source.id()) || !runtime.packFlag(shadow.enabledFlag(), true) || !runtime.hasAddonProgram(shadow.program())) {
                    continue;
                }
                try {
                    shadow.caster().run();
                } catch (RuntimeException exception) {
                    this.failedShadowCasters.add(source.id());
                    Avel.LOGGER.error("Shadow caster of {} failed and was disabled", source.id(), exception);
                } finally {
                    this.draw.close();
                }
            }
        } finally {
            this.shadowModelView = null;
            this.shadowProjection = null;
        }
    }
    //#endif

    @Override
    public boolean projection(float nearPlane, float farPlane, Matrix4f destination) {
        if (!AvelFrameHooks.isInFrame()) return false;
        Matrix4fc camera = AvelFrameHooks.frameInput().projection;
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
        if (!AvelFrameHooks.isInFrame()) return false;
        destination.set(AvelFrameHooks.frameInput().modelView);
        return true;
    }

    //#if MC < 26.3
    private static final class Draw implements AvelGeometryDraw {
        private AvelPipelineRuntime runtime;
        private String sourceId;
        private boolean isOpaque;
        private boolean isShadow;
        private AvelTerrainProgram program;
        private ChaosGpuRenderPass pass;
        private ChaosGpuPipeline pipeline;
        private boolean isHostDepthSaved;
        private int hostClipOrigin;
        private int hostClipDepth;
        private int hostDepthFunc;
        private AvelProfiler profiler;
        private int scope;

        void open(AvelPipelineRuntime runtime, String sourceId, boolean isOpaque, boolean isShadow,
                AvelTerrainProgram program, ChaosGpuRenderPass pass, ChaosGpuPipeline pipeline, AvelProfiler profiler,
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
    //#endif
}
