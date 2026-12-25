package dev.elifian.avel.common.runtime;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.geometry.AvelGeometry;
import dev.elifian.avel.common.api.geometry.AvelGeometryDepthState;
import dev.elifian.avel.common.api.geometry.AvelGeometryDraw;
import dev.elifian.avel.common.api.geometry.AvelGeometryLayer;
import dev.elifian.avel.common.api.geometry.AvelGeometryShadow;
import dev.elifian.avel.common.api.geometry.AvelGeometrySource;
import dev.elifian.avel.common.api.geometry.AvelSceneDepthMode;
import dev.elifian.avel.common.glsl.layout.AvelDrawFlag;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.program.AvelAddonPrograms;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.AvelPropertyKeys;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.draw.AvelSceneBatch;
import dev.elifian.avel.common.runtime.draw.AvelTerrainKeys;
import dev.elifian.avel.common.runtime.frame.AvelSceneDepth;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPrimitive;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
//#else
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import net.minecraft.client.Minecraft;
//#endif

public final class AvelGeometryImpl implements AvelGeometry {
    private final Map<String, AvelGeometrySource> sources = new ConcurrentHashMap<>();
    private final Map<String, String[]> scopeNames = new ConcurrentHashMap<>();
    private final Map<String, AvelSceneDepthMode> sceneDepthModes = new ConcurrentHashMap<>();
    /** Keys of each source's batches by layer, in the terrain and in the far classes; its shadow batches take the opaque ones. */
    private final Map<String, AvelTerrainKeys> terrainKeys = new ConcurrentHashMap<>();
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
        this.terrainKeys.put(source.id(), new AvelTerrainKeys(AvelVertexLayouts.byName(source.format().name())));
        String[] names = new String[AvelGeometryLayer.values().length];
        for (AvelGeometryLayer layer : AvelGeometryLayer.values()) {
            names[layer.ordinal()] = "Geometry " + source.id() + " (" + layer.name().toLowerCase(Locale.ROOT) + ")";
        }
        this.scopeNames.put(source.id(), names);
    }

    /** Adds the draw keys of every source's opaque and translucent batches; its shadow batches take the opaque keys. */
    public void collectDrawKeys(Collection<AvelDrawKey> keys) {
        for (AvelTerrainKeys sourceKeys : this.terrainKeys.values()) {
            keys.add(sourceKeys.key(TerrainLayer.SOLID));
            keys.add(sourceKeys.key(TerrainLayer.TRANSLUCENT));
            keys.add(sourceKeys.farKey(TerrainLayer.SOLID));
            keys.add(sourceKeys.farKey(TerrainLayer.TRANSLUCENT));
        }
    }

    /**
     * Opens a batch of the source's geometry with the plan's far program of the layer, else its terrain program. Camera
     * batches draw into the source's own depth, which joins the scene depth as its {@link AvelSceneDepthMode} decides.
     */
    @Override
    public AvelGeometryDraw begin(String sourceId, AvelGeometryLayer layer) {
        AvelGeometrySource source = this.sources.get(sourceId);
        if (source == null || this.draw.pass != null || !(AvelWorld.runtime() instanceof AvelGraphRuntime runtime)) {
            return null;
        }
        boolean isShadow = layer == AvelGeometryLayer.SHADOW;
        if (isShadow && source.shadow() == null || runtime.isRenderingShadow() != isShadow) return null;
        boolean isTranslucent = layer == AvelGeometryLayer.TRANSLUCENT;
        AvelSceneDraws sceneDraws = runtime.terrainDraws(isTranslucent ? TerrainLayer.TRANSLUCENT : TerrainLayer.SOLID);
        if (sceneDraws == null) return null;
        AvelDrawKey key = this.drawKey(runtime, sceneDraws, source, layer);
        if (!sceneDraws.covers(key)) return null;
        AvelSceneDepth sceneDepth = runtime.frame().sceneDepth();
        AvelProfiler profiler = AvelRuntimeManager.get().profiler();
        int scope = profiler.begin(AvelProfileKind.EXTERNAL, this.scopeNames.get(sourceId)[layer.ordinal()]);
        ChaosGpuRenderPass pass = ChaosGpu.executor().beginRenderPass("avel " + sourceId);
        if (restoresMainTarget(isShadow)) pass.retainRenderTarget();
        ChaosGpuTexture depth = isShadow ? null : sceneDepth.drawGeometryDepth(sourceId);
        ChaosGpuTexture albedo = source.format().usesSurfaceDetail() ? runtime.fixedTextures().surfaceDetail() : null;
        ChaosGpuPipeline pipeline = this.draw.batch.begin(sceneDraws, pass, key, beginBlend(isTranslucent), GEOMETRY_STATE, albedo, AvelDrawFlag.NO_FLAGS, depth);
        if (pipeline == null) {
            pass.close();
            profiler.end(scope);
            return null;
        }
        if (!isShadow && this.joinsSceneDepth(runtime, source)) sceneDepth.markGeometryInScene(sourceId);
        this.draw.open(sceneDepth, sourceId, layer == AvelGeometryLayer.OPAQUE, isShadow, pass, pipeline, profiler, scope);
        return this.draw;
    }

    /**
     * Key of a source's batches of a layer: its far class's when the plan draws that class with the source's own
     * program, else its terrain class's, so a source the pack has no program for never draws with another's.
     */
    private AvelDrawKey drawKey(AvelGraphRuntime runtime, AvelSceneDraws sceneDraws, AvelGeometrySource source, AvelGeometryLayer layer) {
        AvelTerrainKeys keys = this.terrainKeys.get(source.id());
        TerrainLayer terrainLayer = layer == AvelGeometryLayer.TRANSLUCENT ? TerrainLayer.TRANSLUCENT : TerrainLayer.SOLID;
        AvelDrawKey farKey = keys.farKey(terrainLayer);
        return runtime.drawsFar(addonProgram(source, layer)) && sceneDraws.covers(farKey) ? farKey : keys.key(terrainLayer);
    }

    private static String addonProgram(AvelGeometrySource source, AvelGeometryLayer layer) {
        return switch (layer) {
            case OPAQUE -> source.opaqueProgram();
            case TRANSLUCENT -> source.translucentProgram();
            case SHADOW -> source.shadow().program();
        };
    }

    /** AUTO leaves a source out of the scene depth when the pack composes its geometry with programs of its own. */
    private boolean joinsSceneDepth(AvelGraphRuntime runtime, AvelGeometrySource source) {
        return switch (this.sceneDepthModes.getOrDefault(source.id(), AvelSceneDepthMode.AUTO)) {
            case AUTO -> !runtime.composesAddonGeometry(source.opaqueProgram(), source.translucentProgram());
            case MERGED -> true;
            case SEPARATE -> false;
        };
    }

    @Override
    public AvelGeometryDepthState depthState(String sourceId) {
        if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelGraphRuntime runtime)) {
            return null;
        }
        return runtime.frame().sceneDepth().geometryDepthState(sourceId);
    }

    @Override
    public void clearDepth(String sourceId) {
        if (this.sources.containsKey(sourceId) && AvelWorld.runtime() instanceof AvelGraphRuntime runtime) {
            runtime.frame().sceneDepth().clearGeometryDepth(sourceId);
        }
    }

    @Override
    public void setSceneDepthMode(String sourceId, AvelSceneDepthMode mode) {
        this.sceneDepthModes.put(sourceId, mode);
    }

    /** Whether any mod draws its own scene geometry; sources register at mod init, before a pack loads. */
    public boolean hasSources() {
        return !this.sources.isEmpty();
    }

    public int sceneReach() {
        int reach = 0;
        for (AvelGeometrySource source : this.sources.values()) reach = Math.max(reach, source.reach().getAsInt());
        return reach;
    }

    public int drawnReach() {
        int reach = 0;
        for (AvelGeometrySource source : this.sources.values()) reach = Math.max(reach, source.drawnReach().getAsInt());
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
        if (this.sources.isEmpty() || !(AvelWorld.runtime() instanceof AvelGraphRuntime runtime)) return;
        AvelSceneDraws sceneDraws = runtime.frame().sceneDraws();
        if (sceneDraws == null) return;
        this.shadowModelView = modelView;
        this.shadowProjection = projection;
        try {
            for (AvelGeometrySource source : this.sources.values()) {
                AvelGeometryShadow shadow = source.shadow();
                if (shadow == null || this.failedShadowCasters.contains(source.id()) || !runtime.packFlag(shadow.enabledFlag(), true) || !sceneDraws.covers(this.drawKey(runtime, sceneDraws, source, AvelGeometryLayer.SHADOW))) {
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
        if (!AvelWorldFrame.isInFrame()) return false;
        Matrix4fc camera = AvelWorldFrame.frameInput().projection;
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
        if (!AvelWorldFrame.isInFrame()) return false;
        destination.set(AvelWorldFrame.frameInput().modelView);
        return true;
    }

    private static final class Draw implements AvelGeometryDraw {
        private final AvelSceneBatch batch = new AvelSceneBatch();
        private AvelSceneDepth sceneDepth;
        private String sourceId;
        private boolean isOpaque;
        private boolean isShadow;
        private ChaosGpuRenderPass pass;
        private ChaosGpuPipeline pipeline;
        private AvelProfiler profiler;
        private int scope;

        void open(AvelSceneDepth sceneDepth, String sourceId, boolean isOpaque, boolean isShadow, ChaosGpuRenderPass pass, ChaosGpuPipeline pipeline, AvelProfiler profiler, int scope) {
            this.sceneDepth = sceneDepth;
            this.sourceId = sourceId;
            this.isOpaque = isOpaque;
            this.isShadow = isShadow;
            this.pass = pass;
            this.pipeline = pipeline;
            this.profiler = profiler;
            this.scope = scope;
        }

        @Override
        public void setMatrices(Matrix4fc modelView, Matrix4fc projection) {
            restore();
            this.batch.setMatrices(modelView, projection);
            if (!this.isShadow) this.sceneDepth.setGeometryProjection(this.sourceId, projection);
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
            this.batch.end();
            restoreHostState();
            openPass.close();
            if (this.isOpaque) this.sceneDepth.copyGeometryOpaqueDepth(this.sourceId);
            this.sceneDepth = null;
            this.pipeline = null;
            this.profiler.end(this.scope);
            this.profiler = null;
        }

        //#if MC < 26.3
        private final ChaosGpuHostState hostState = new ChaosGpuHostState();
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
        //$$ if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelGraphRuntime runtime)) {
            //$$ return null;
        //$$ }
        //$$ return runtime.frame().sceneDepth().geometryDepth(sourceId, opaqueOnly);
    //$$ }
//$$
    //$$ private static final ChaosGpuRenderState GEOMETRY_STATE = ChaosGpuRenderState.create().cullMode(ChaosGpuRenderState.CullMode.BACK).depthTest(ChaosGpuCompare.LESS_EQUAL).depthWrite(true);
//$$
    //$$ private static ChaosGpuBlend beginBlend(boolean isTranslucent) {
        //$$ return isTranslucent ? ChaosGpuBlend.ALPHA : ChaosGpuBlend.OFF;
    //$$ }
//$$
    //$$ private static boolean restoresMainTarget(boolean isShadow) {
        //$$ return true;
    //$$ }
    //#else
    @Override
    public int depthTexture(String sourceId, boolean opaqueOnly) {
        if (!this.sources.containsKey(sourceId) || !(AvelWorld.runtime() instanceof AvelGraphRuntime runtime)) {
            return 0;
        }
        return ChaosGlInterop.id(runtime.frame().sceneDepth().geometryDepth(sourceId, opaqueOnly));
    }

    /** GL depth, cull and offset stay as the source set them. */
    private static final ChaosGpuRenderState GEOMETRY_STATE = ChaosGpuRenderState.create();

    /** The blend the source set, with the light layer turned on for the draw. */
    private static ChaosGpuBlend beginBlend(boolean isTranslucent) {
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        return AvelBlendTracker.current();
    }

    private static boolean restoresMainTarget(boolean isShadow) {
        return !isShadow && !Minecraft.useShaderTransparency();
    }
    //#endif
}
