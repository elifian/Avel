//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.pass.AvelPhase;
import dev.elifian.avel.common.api.pass.AvelPhaseRenderer;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.world.AvelWorld;
import dev.engine_room.flywheel.api.backend.Engine;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.backend.compile.InstancingPrograms;
import dev.engine_room.flywheel.backend.engine.EngineImpl;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedDrawManager;
import dev.engine_room.flywheel.backend.gl.GlCompat;
import dev.engine_room.flywheel.lib.backend.SimpleBackend;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.world.level.LevelAccessor;

/** Flywheel instancing backend that is chosen while a pack is installed and draws through the pack programs. */
public final class AvelFlywheelBackend {
    private static final String BACKEND_NAME = "flywheel_instancing";
    private static final int PRIORITY = 2000;
    private static final int MAX_ORIGIN_DISTANCE = 256;
    private static final Set<AvelFlywheelShadowSource> SHADOW_SOURCES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final boolean HAS_DRAW_HOOKS = hasDrawHooks();

    private static AvelPhaseRenderer.Registration shadowCasters;

    private AvelFlywheelBackend() {
    }

    public static void register() {
        SimpleBackend.builder()
                .engineFactory(AvelFlywheelBackend::createEngine)
                .priority(PRIORITY)
                .supported(AvelFlywheelBackend::isSupported)
                .register(Avel.id(BACKEND_NAME));
    }

    public static void forgetShadowSource(AvelFlywheelShadowSource source) {
        SHADOW_SOURCES.remove(source);
        if (!SHADOW_SOURCES.isEmpty() || shadowCasters == null) return;
        AvelApi.get().unregisterPhaseRenderer(shadowCasters);
        shadowCasters = null;
    }

    private static boolean isSupported() {
        return AvelWorld.isInstalled() && HAS_DRAW_HOOKS && GlCompat.SUPPORTS_INSTANCING && InstancingPrograms.allLoaded();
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
        InstancedDrawManager drawManager = new InstancedDrawManager(InstancingPrograms.get());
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
        for (AvelFlywheelShadowSource source : SHADOW_SOURCES) AvelFlywheelDraws.drawShadowCasters(source, context.poseStack().last().pose(), cullRange);
    }
}
