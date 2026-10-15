package dev.elifian.chaoslumen.common.debug;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.hook.LumenFrameHooks;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;

import java.util.HashMap;
import java.util.Map;

public final class LumenGlDebug {
    private static final long SUMMARY_INTERVAL_NANOS = 30_000_000_000L;
    private static final int MAX_TRACKED_MESSAGES = 256;
    private static final Map<String, Repeat> REPEATS = new HashMap<>();
    private static volatile LumenWorldPhase phase;

    private LumenGlDebug() {
    }

    public static void enterPhase(LumenWorldPhase current) {
        phase = current;
    }

    public static boolean shouldLog(Object entry) {
        String key = String.valueOf(entry);
        long now = System.nanoTime();
        synchronized (REPEATS) {
            Repeat repeat = REPEATS.get(key);
            if (repeat == null) {
                if (REPEATS.size() >= MAX_TRACKED_MESSAGES) {
                    REPEATS.clear();
                }
                REPEATS.put(key, new Repeat(now));
                logFirst(key);
                return false;
            }
            repeat.total++;
            repeat.sinceSummary++;
            if (now - repeat.lastSummary >= SUMMARY_INTERVAL_NANOS) {
                ChaosLumen.LOGGER.warn("OpenGL debug message repeated {} times in the last {} s ({} total): {} [{}]",
                        repeat.sinceSummary, (now - repeat.lastSummary) / 1_000_000_000L, repeat.total, key, context());
                repeat.sinceSummary = 0;
                repeat.lastSummary = now;
            }
            return false;
        }
    }

    private static void logFirst(String key) {
        if (!key.contains("type=ERROR")) {
            ChaosLumen.LOGGER.info("OpenGL debug message: {} [{}]", key, context());
            return;
        }
        ChaosLumen.LOGGER.warn("OpenGL error: {} [{}]; repeats are summarised every {} s",
                key, context(), SUMMARY_INTERVAL_NANOS / 1_000_000_000L, new GlCallSite());
    }

    private static String context() {
        StringBuilder builder = new StringBuilder();
        if (LumenFrameHooks.isInFrame()) {
            builder.append("world frame, phase=").append(phase);
        } else {
            builder.append("outside world frame");
        }
        String shader = LumenShaderHooks.replacedShaderName();
        if (shader != null) {
            builder.append(", vanilla shader replaced by pack program: ").append(shader);
        }
        ShaderInstance active = RenderSystem.isOnRenderThread() ? RenderSystem.getShader() : null;
        if (active != null) {
            builder.append(", RenderSystem shader=").append(active.getName());
        }
        builder.append(", thread=").append(Thread.currentThread().getName());
        return builder.toString();
    }

    private static final class Repeat {
        private long total = 1;
        private long sinceSummary;
        private long lastSummary;

        private Repeat(long now) {
            this.lastSummary = now;
        }
    }

    private static final class GlCallSite extends Throwable {
        private GlCallSite() {
            super("call site (exact only when GL debug output is synchronous)");
        }
    }
}
