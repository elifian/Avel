package dev.elifian.chaoslumen.common.runtime.frame;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.Window;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.lwjgl.glfw.GLFW;

public final class LumenFramePacer {
    private static final int VANILLA_UNLIMITED_FRAMERATE = 260;
    private static final int UNKNOWN_REFRESH_RATE = Integer.MAX_VALUE;
    private static final long MONITOR_RECHECK_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final long NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);
    private static final float BOOSTED_MONITOR_FACTOR = 1.5f;
    private static final long UNPACED = 0L;

    private final Supplier<LumenConfig> config;
    private final BooleanSupplier isPackActive;
    private int monitorRefreshRate = UNKNOWN_REFRESH_RATE;
    private long nextMonitorCheckNanos = System.nanoTime();
    private int capFramerate = VANILLA_UNLIMITED_FRAMERATE;

    public LumenFramePacer(Supplier<LumenConfig> config, BooleanSupplier isPackActive) {
        this.config = config;
        this.isPackActive = isPackActive;
    }

    public int limitFramerate(Minecraft minecraft, int vanillaLimit) {
        LumenConfig settings = this.config.get();
        this.capFramerate = vanillaLimit;
        if (minecraft.getOverlay() == null) {
            throttleWhenIdle(minecraft, settings);
        }
        if (settings.get(LumenConfig.ADAPTIVE_FRAME_PACING) && this.isPackActive.getAsBoolean()) {
            paceToTarget(minecraft.getWindow(), settings.get(LumenConfig.FRAME_PACING_TARGET_FPS));
        }
        return this.capFramerate;
    }

    public boolean shouldRenderWorld(Minecraft minecraft) {
        return !this.config.get().get(LumenConfig.BACKGROUND_THROTTLING) || !isMinimized(minecraft.getWindow());
    }

    public long pacedFrameNanos() {
        if (this.capFramerate >= VANILLA_UNLIMITED_FRAMERATE) {
            return UNPACED;
        }
        return NANOS_PER_SECOND / this.capFramerate;
    }

    private void throttleWhenIdle(Minecraft minecraft, LumenConfig settings) {
        if (settings.get(LumenConfig.BACKGROUND_THROTTLING) && isInBackground(minecraft)) {
            lowerCapTo(settings.get(LumenConfig.BACKGROUND_FPS));
        }
        if (settings.get(LumenConfig.MENU_THROTTLING) && isPausedOrLoading(minecraft)) {
            lowerCapTo(settings.get(LumenConfig.MENU_FPS));
        }
    }

    private void paceToTarget(Window window, int targetFps) {
        if (targetFps == LumenConfig.BOOSTED_MONITOR_FRAME_PACING_TARGET) {
            lowerCapTo(Math.round(monitorRefreshRate(window) * BOOSTED_MONITOR_FACTOR));
        } else if (targetFps == LumenConfig.MONITOR_FRAME_PACING_TARGET) {
            lowerCapTo(monitorRefreshRate(window));
        } else {
            lowerCapTo(targetFps);
        }
    }

    private void lowerCapTo(int framerate) {
        if (framerate < this.capFramerate) {
            this.capFramerate = framerate;
        }
    }

    private int monitorRefreshRate(Window window) {
        long now = System.nanoTime();
        if (now - this.nextMonitorCheckNanos >= 0) {
            this.monitorRefreshRate = queryMonitorRefreshRate(window);
            this.nextMonitorCheckNanos = now + MONITOR_RECHECK_NANOS;
        }
        return this.monitorRefreshRate;
    }

    private static int queryMonitorRefreshRate(Window window) {
        Monitor monitor = window.findBestMonitor();
        if (monitor == null) {
            return UNKNOWN_REFRESH_RATE;
        }
        int refreshRate = monitor.getCurrentMode().getRefreshRate();
        return refreshRate > 0 ? refreshRate : UNKNOWN_REFRESH_RATE;
    }

    private static boolean isInBackground(Minecraft minecraft) {
        return !minecraft.isWindowActive() || isMinimized(minecraft.getWindow());
    }

    private static boolean isMinimized(Window window) {
        return GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
    }

    private static boolean isPausedOrLoading(Minecraft minecraft) {
        return isPaused(minecraft) || isLoading(minecraft);
    }

    private static boolean isPaused(Minecraft minecraft) {
        return minecraft.isPaused() || minecraft.screen instanceof PauseScreen;
    }

    private static boolean isLoading(Minecraft minecraft) {
        boolean hasNoWorldYet = minecraft.level == null || minecraft.player == null;
        return hasNoWorldYet || minecraft.screen instanceof ReceivingLevelScreen;
    }
}
