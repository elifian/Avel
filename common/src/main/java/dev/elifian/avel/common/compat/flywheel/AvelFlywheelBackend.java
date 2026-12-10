//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.event.AvelListener;
import dev.elifian.avel.common.api.pack.AvelPackInfo;
import dev.elifian.avel.common.api.pass.AvelPhase;
import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.engine_room.flywheel.api.backend.Backend;
import dev.engine_room.flywheel.api.backend.BackendManager;
import dev.engine_room.flywheel.api.backend.Engine;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.backend.compile.IndirectPrograms;
import dev.engine_room.flywheel.backend.compile.InstancingPrograms;
import dev.engine_room.flywheel.backend.engine.AbstractInstancer;
import dev.engine_room.flywheel.backend.engine.DrawManager;
import dev.engine_room.flywheel.backend.engine.EngineImpl;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectCullingGroup;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectDrawManager;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedDrawManager;
import dev.engine_room.flywheel.backend.gl.GlCompat;
import dev.engine_room.flywheel.impl.FlwConfig;
import dev.engine_room.flywheel.lib.backend.SimpleBackend;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Flywheel backend that is chosen while a pack is installed and draws through the pack programs, indirect where the GPU allows it. */
public final class AvelFlywheelBackend {
    private static final String BACKEND_NAME = "flywheel_instancing";
    private static final int PRIORITY = 2000;
    private static final int MAX_ORIGIN_DISTANCE = 256;
    private static final Set<AvelFlywheelShadowSource> SHADOW_SOURCES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final boolean HAS_DRAW_HOOKS = hasDrawHooks();
    private static final boolean HAS_INDIRECT_HOOKS = AvelFlywheelShadowGroup.class.isAssignableFrom(IndirectCullingGroup.class) && AvelFlywheelShadowSource.class.isAssignableFrom(IndirectDrawManager.class);
    private static final Matrix4f CULL_VIEW_PROJECTION = new Matrix4f();

    private static AvelPhaseRenderer.Registration shadowCasters;
    private static boolean isReselectPending;

    private AvelFlywheelBackend() {
    }

    public static void register() {
        SimpleBackend.builder()
                .engineFactory(AvelFlywheelBackend::createEngine)
                .priority(PRIORITY)
                .supported(AvelFlywheelBackend::isSupported)
                .register(Avel.id(BACKEND_NAME));
        AvelRuntimeManager.get().registerListener(new AvelListener() {
            @Override
            public void packLoaded(AvelPackInfo pack, boolean isReload) {
                isReselectPending = true;
            }

            @Override
            public void frameBegin(float partialTick) {
                if (isReselectPending) isReselectPending = !reselectConfiguredBackend();
            }
        });
    }

    /** Returns false while the configured backend is not usable yet (no level, or pack programs still compiling), so the next frame retries. */
    private static boolean reselectConfiguredBackend() {
        if (!AvelRuntimeManager.get().setting(AvelConfig.FLYWHEEL_BACKEND_RESELECT)) return true;
        Backend configured = FlwConfig.INSTANCE.backend();
        if (configured == BackendManager.currentBackend()) return true;
        if (Minecraft.getInstance().level == null || !configured.isSupported()) return false;
        Avel.LOGGER.info("Re-selecting Flywheel backend {} now that the pack is loaded", Backend.REGISTRY.getIdOrThrow(configured));
        Minecraft.getInstance().levelRenderer.allChanged();
        return true;
    }

    public static void forgetShadowSource(AvelFlywheelShadowSource source) {
        SHADOW_SOURCES.remove(source);
        if (!SHADOW_SOURCES.isEmpty() || shadowCasters == null) return;
        AvelApi.get().unregisterPhaseRenderer(shadowCasters);
        shadowCasters = null;
    }

    public static boolean castsShadows(AvelFlywheelShadowSource source) {
        return SHADOW_SOURCES.contains(source);
    }

    private static boolean isSupported() {
        return AvelWorld.isInstalled() && HAS_DRAW_HOOKS && (isIndirectSupported() || GlCompat.SUPPORTS_INSTANCING && InstancingPrograms.allLoaded());
    }

    private static boolean isIndirectSupported() {
        return HAS_INDIRECT_HOOKS && GlCompat.SUPPORTS_INDIRECT && IndirectPrograms.allLoaded() && AvelFlywheelProgram.canMirrorStorage();
    }

    private static boolean hasDrawHooks() {
        if (!AvelFlywheelMaterialHooks.class.isAssignableFrom(MaterialRenderState.class)) return false;
        try {
            MaterialRenderState.class.getMethod("setup", Material.class);
            MaterialRenderState.class.getMethod("setupOit", Material.class);
            MaterialRenderState.class.getMethod("reset");
            return true;
        } catch (NoSuchMethodException exception) {
            return false;
        }
    }

    private static Engine createEngine(LevelAccessor level) {
        DrawManager<? extends AbstractInstancer<?>> drawManager = isIndirectSupported() ? new IndirectDrawManager(IndirectPrograms.get()) : new InstancedDrawManager(InstancingPrograms.get());
        if (drawManager instanceof AvelFlywheelShadowSource source) trackShadowSource(source);
        return new EngineImpl(level, drawManager, MAX_ORIGIN_DISTANCE);
    }

    private static void trackShadowSource(AvelFlywheelShadowSource source) {
        SHADOW_SOURCES.add(source);
        if (shadowCasters != null) return;
        shadowCasters = AvelApi.get().registerPhaseRenderer(AvelPhaseRenderer.Registration.inPhase(Avel.MOD_ID, AvelPhase.BLOCK_ENTITIES, AvelProgramFamily.BLOCK, AvelFlywheelBackend::drawShadowCasters).castingShadow().boundedBy(AvelFlywheelShadowBounds::collect));
    }

    private static void drawShadowCasters(AvelPhaseRenderer.Context context) {
        int cullRange = AvelRuntimeManager.get().setting(AvelConfig.SHADOW_BLOCK_ENTITY_DISTANCE);
        if (!context.isShadowPass() || cullRange == 0) return;
        Matrix4f modelView = context.poseStack().last().pose();
        writeCullViewProjection(context.projection(), modelView, context.camera().getPosition());
        for (AvelFlywheelShadowSource source : SHADOW_SOURCES) {
            AvelFlywheelDraws.drawShadowCasters(source, modelView, CULL_VIEW_PROJECTION, cullRange);
        }
    }

    private static void writeCullViewProjection(Matrix4fc projection, Matrix4f modelView, Vec3 camera) {
        VisualizationManager visualization = VisualizationManager.get(Minecraft.getInstance().level);
        Vec3i origin = visualization != null ? visualization.renderOrigin() : Vec3i.ZERO;
        CULL_VIEW_PROJECTION.set(projection).mul(modelView).translate((float) (origin.getX() - camera.x), (float) (origin.getY() - camera.y), (float) (origin.getZ() - camera.z));
    }
}
