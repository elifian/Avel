package dev.elifian.avel.common.runtime;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.geometry.AvelGeometry;
import dev.elifian.avel.common.api.geometry.AvelGeometryDepthState;
import dev.elifian.avel.common.api.geometry.AvelGeometryDraw;
import dev.elifian.avel.common.api.geometry.AvelGeometryLayer;
import dev.elifian.avel.common.api.geometry.AvelGeometryShadow;
import dev.elifian.avel.common.api.geometry.AvelGeometrySource;
import dev.elifian.avel.common.api.geometry.AvelSceneDepthMode;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelAddonPrograms;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPropertyKeys;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pass.AvelPipelineRuntime;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.world.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.hook.AvelFrameHooks;
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
//#if MC < 26.3
import net.minecraft.client.Minecraft;
//#endif
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPrimitive;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
//#else
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif

public final class AvelGeometryImpl implements AvelGeometry {
    private final Map<String, AvelGeometrySource> sources = new ConcurrentHashMap<>();
    private final Map<String, String[]> scopeNames = new ConcurrentHashMap<>();
    private final Map<String, AvelSceneDepthMode> sceneDepthModes = new ConcurrentHashMap<>();
    private final Set<AvelTerrainProgram> failedPrograms = ConcurrentHashMap.newKeySet();
    private final Set<String> failedShadowCasters = ConcurrentHashMap.newKeySet();
    private final Draw draw = new Draw();
    private Matrix4fc shadowModelView;
    private Matrix4fc shadowProjection;

    @Override
    public void register(AvelGeometrySource source) {
        AvelVertexLayouts.registerAddon(source.format().name(), source.format().attributes(), source.format().declarations(), source.format().init(), source.format().fragment());
        AvelAddonPrograms.register(source.opaqueProgram(), AvelProgramKind.GBUFFERS_TERRAIN, source.projectionUniform());
        AvelAddonPrograms.register(source.translucentProgram(), AvelProgramKind.GBUFFERS_WATER, source.projectionUniform());
        if (source.shadow() != null) {
            AvelAddonPrograms.register(source.shadow().program(), AvelProgramKind.SHADOW_SOLID, null);
            AvelPropertyKeys.registerAddonFlag(source.shadow().enabledFlag());
        }
        source.macros().forEach(AvelAddonPrograms::defineMacro);
        this.failedShadowCasters.remove(source.id());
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
        boolean restoresMainTarget = restoresMainTarget(isShadow);
        //#if MC >= 26.3
        //$$ ChaosGpu.executor().captureHostState(this.draw.hostState, DRAW_HOST_STATE);
        //#endif
        ChaosGpuRenderPass pass = ChaosGpu.executor().beginRenderPass("avel " + sourceId);
        if (restoresMainTarget) pass.retainRenderTarget();
        if (!isShadow) {
            runtime.drawIntoGeometryDepth(sourceId);
            runtime.markGeometryInScene(sourceId, this.sceneDepthModes.getOrDefault(sourceId, AvelSceneDepthMode.AUTO), source.opaqueProgram(), source.translucentProgram());
        }
        //#if MC < 26.3
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        //#endif
        runtime.setBindingForeignGeometry(true, source.format().usesSurfaceDetail());
        try {
            //#if MC >= 26.3
            //$$ program.bind(pass, layout, layer == AvelGeometryLayer.TRANSLUCENT ? ChaosGpuBlend.ALPHA : ChaosGpuBlend.OFF, GEOMETRY_STATE);
            //#else
            program.bind(pass, layout);
            //#endif
        } catch (RuntimeException exception) {
            if (restoresMainTarget) program.unbind();
            runtime.drawIntoGeometryDepth(null);
            pass.close();
            //#if MC >= 26.3
            //$$ ChaosGpu.executor().restoreHostState(this.draw.hostState);
            //#endif
            profiler.end(scope);
            this.failedPrograms.add(program);
            Avel.LOGGER.error("Pack program for {} {} failed to bind", sourceId, layer, exception);
            return null;
        } finally {
            runtime.setBindingForeignGeometry(false, false);
        }
        this.draw.open(runtime, sourceId, isOpaque, isShadow, program, pass, program.pipeline(layout), profiler, scope);
        return this.draw;
    }

    @Override
    public AvelGeometryDepthState depthState(String sourceId) {
        if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime)) {
            return null;
        }
        return runtime.geometryDepthState(sourceId);
    }

    @Override
    public void clearDepth(String sourceId) {
        if (this.sources.containsKey(sourceId) && AvelWorld.runtime() instanceof AvelPipelineRuntime runtime) {
            runtime.clearGeometryDepth(sourceId);
        }
    }

    @Override
    public void setSceneDepthMode(String sourceId, AvelSceneDepthMode mode) {
        this.sceneDepthModes.put(sourceId, mode);
    }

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

    private static final class Draw implements AvelGeometryDraw {
        private AvelPipelineRuntime runtime;
        private String sourceId;
        private boolean isOpaque;
        private boolean isShadow;
        private AvelTerrainProgram program;
        private ChaosGpuRenderPass pass;
        private ChaosGpuPipeline pipeline;
        private final ChaosGpuHostState hostState = new ChaosGpuHostState();
        private AvelProfiler profiler;
        private int scope;

        void open(AvelPipelineRuntime runtime, String sourceId, boolean isOpaque, boolean isShadow, AvelTerrainProgram program, ChaosGpuRenderPass pass, ChaosGpuPipeline pipeline, AvelProfiler profiler, int scope) {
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
            if (!this.isShadow) this.runtime.setGeometryProjection(this.sourceId, projection);
        }

        @Override
        public int uniform(String name) {
            return this.pipeline.uniform(name);
        }

        @Override
        public void uniform1f(int location, float value) {
            restore();
            if (location >= 0) this.pass.uniformFloat(location, value);
        }

        @Override
        public void uniform3f(int location, float x, float y, float z) {
            restore();
            if (location >= 0) this.pass.uniformFloat3(location, x, y, z);
        }

        @Override
        public void uniform4f(int location, float x, float y, float z, float w) {
            restore();
            if (location >= 0) this.pass.uniformFloat4(location, x, y, z, w);
        }

        @Override
        public void uniform1i(int location, int value) {
            restore();
            if (location >= 0) this.pass.uniformInt(location, value);
        }

        @Override
        public void uniformMatrix4(int location, Matrix4fc matrix) {
            restore();
            if (location >= 0) this.pass.uniformMatrix4(location, matrix);
        }

        @Override
        public void close() {
            ChaosGpuRenderPass openPass = this.pass;
            if (openPass == null) return;
            this.pass = null;
            try {
                this.program.unbind();
            } finally {
                restoreHostState();
                openPass.close();
                this.runtime.drawIntoGeometryDepth(null);
                if (this.isOpaque) this.runtime.copyGeometryOpaqueDepth(this.sourceId);
                this.runtime = null;
                this.program = null;
                this.pipeline = null;
                this.profiler.end(this.scope);
                this.profiler = null;
            }
        }

        //#if MC < 26.3
        private boolean isHostStateSaved;
        //#endif

//#if MC < 26.3
        private void restore() {
            if (this.isHostStateSaved) return;
            this.pass.restorePipeline();
            this.isHostStateSaved = true;
            ChaosGpu.executor().captureHostState(this.hostState, ChaosGpuHostState.RENDER_STATE);
            ChaosGlInterop.useStandardDepth();
        }
//#else
        //$$ private void restore() {
        //$$ }
//#endif

//#if MC >= 26.3
        //$$ private void restoreHostState() {
            //$$ ChaosGpu.executor().restoreHostState(this.hostState);
        //$$ }
//$$
        //$$ @Override
        //$$ public void drawIndexed(ChaosGpuVertexInput vertices, ChaosGpuBuffer indices, boolean wideIndices, int indexCount) {
            //$$ this.pass.setVertexInput(vertices);
            //$$ this.pass.drawIndexed(ChaosGpuPrimitive.TRIANGLES, indices, wideIndices, indexCount, 1, 0, 0);
        //$$ }
//#else
        private void restoreHostState() {
            if (!this.isHostStateSaved) return;
            this.isHostStateSaved = false;
            ChaosGpu.executor().restoreHostState(this.hostState);
        }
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
//$$
    //$$ private static final int DRAW_HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT;
    //$$ private static final ChaosGpuRenderState GEOMETRY_STATE = ChaosGpuRenderState.create().cullMode(ChaosGpuRenderState.CullMode.BACK).depthTest(ChaosGpuCompare.LESS_EQUAL).depthWrite(true);
//$$
    //$$ private static boolean restoresMainTarget(boolean isShadow) {
        //$$ return true;
    //$$ }
    //#else
    @Override
    public int depthTexture(String sourceId, boolean opaqueOnly) {
        if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelPipelineRuntime runtime)) {
            return 0;
        }
        return ChaosGlInterop.id(runtime.geometryDepth(sourceId, opaqueOnly));
    }

    private static boolean restoresMainTarget(boolean isShadow) {
        return !isShadow && !Minecraft.useShaderTransparency();
    }
    //#endif
}
