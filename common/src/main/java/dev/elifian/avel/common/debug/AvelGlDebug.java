//#file-if MC < 26.3
package dev.elifian.avel.common.debug;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;

public final class AvelGlDebug {
    private static final long SUMMARY_INTERVAL_NANOS = 30_000_000_000L;
    private static final String DEBUG_CALLBACK = "org.lwjgl.opengl.GLDebugMessage";
    private static final int MAX_TRACKED_MESSAGES = 256;
    private static final Map<String, Repeat> REPEATS = new HashMap<>();
    private static volatile AvelWorldPhase phase;
    private static volatile ShaderInstance replacedShader;

    private AvelGlDebug() {
    }

    public static void enterPhase(AvelWorldPhase current) {
        phase = current;
    }

    public static void setReplacedShader(ShaderInstance shader) {
        replacedShader = shader;
    }

    public static boolean shouldLog(Object entry) {
        String key = String.valueOf(entry);
        long now = ChaosClock.nanos();
        synchronized (REPEATS) {
            Repeat repeat = REPEATS.get(key);
            if (repeat == null) {
                if (REPEATS.size() >= MAX_TRACKED_MESSAGES) REPEATS.clear();
                REPEATS.put(key, new Repeat(now));
                logFirst(key);
                return false;
            }
            repeat.total++;
            repeat.sinceSummary++;
            if (now - repeat.lastSummary >= SUMMARY_INTERVAL_NANOS) {
                Avel.LOGGER.warn("OpenGL debug message repeated {} times in the last {} s ({} total): {} [{}]", repeat.sinceSummary, (now - repeat.lastSummary) / 1_000_000_000L, repeat.total, key, context());
                repeat.sinceSummary = 0;
                repeat.lastSummary = now;
            }
            return false;
        }
    }

    private static void logFirst(String key) {
        if (!key.contains("type=ERROR")) {
            Avel.LOGGER.info("OpenGL debug message: {} [{}]", key, context());
            return;
        }
        StackWalker.StackFrame caller = caller();
        if (caller != null && isOwn(caller)) {
            Avel.LOGGER.warn("OpenGL error: {} [{}]; repeats are summarised every {} s", key, context(), SUMMARY_INTERVAL_NANOS / 1_000_000_000L, new GlCallSite());
            return;
        }
        Avel.LOGGER.warn("OpenGL error: {} [{}, caller={}]; repeats are summarised every {} s", key, context(), caller == null ? "unknown" : caller.toStackTraceElement(), SUMMARY_INTERVAL_NANOS / 1_000_000_000L);
    }

    private static StackWalker.StackFrame caller() {
        return StackWalker.getInstance().walk(frames -> frames.dropWhile(frame -> !frame.getClassName().startsWith(DEBUG_CALLBACK))
                .skip(1)
                .filter(frame -> isOwn(frame) || !isGlWrapper(frame.getClassName()))
                .findFirst()
                .orElse(null));
    }

    private static boolean isOwn(StackWalker.StackFrame frame) {
        String method = frame.getMethodName();
        return frame.getClassName().startsWith("dev.elifian.") || method.contains("avel$") || method.contains("chaoslib$");
    }

    private static boolean isGlWrapper(String className) {
        return className.startsWith("org.lwjgl.") || className.startsWith("com.mojang.blaze3d.") || className.startsWith("net.minecraft.");
    }

    private static String context() {
        StringBuilder builder = new StringBuilder();
        AvelWorldPhase current = phase;
        if (current != null && current != AvelWorldPhase.FRAME_END) builder.append("world frame, phase=").append(current);
        else builder.append("outside world frame");
        ShaderInstance replaced = replacedShader;
        if (replaced != null) builder.append(", vanilla shader replaced by pack program: ").append(replaced.getName());
        ShaderInstance active = RenderSystem.isOnRenderThread() ? RenderSystem.getShader() : null;
        if (active != null) builder.append(", RenderSystem shader=").append(active.getName());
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
