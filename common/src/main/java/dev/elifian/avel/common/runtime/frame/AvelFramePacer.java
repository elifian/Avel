package dev.elifian.avel.common.runtime.frame;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.Window;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
//#if MC >= 26.3
//$$ import net.minecraft.client.gui.screens.LevelLoadingScreen;
//#endif
//#if MC < 26.3
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.lwjgl.glfw.GLFW;
//#endif

public final class AvelFramePacer {
    private static final int VANILLA_UNLIMITED_FRAMERATE = 260;
    private static final int UNKNOWN_REFRESH_RATE = Integer.MAX_VALUE;
    private static final long MONITOR_RECHECK_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final long NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);
    private static final float BOOSTED_MONITOR_FACTOR = 1.5f;
    private static final long UNPACED = 0L;

    private final Supplier<AvelConfig> config;
    private final BooleanSupplier isPackActive;
    private int monitorRefreshRate = UNKNOWN_REFRESH_RATE;
    private long nextMonitorCheckNanos = ChaosClock.nanos();
    private int capFramerate = VANILLA_UNLIMITED_FRAMERATE;
    private int clientTicksThisFrame;

    public AvelFramePacer(Supplier<AvelConfig> config, BooleanSupplier isPackActive) {
        this.config = config;
        this.isPackActive = isPackActive;
    }

    public int limitFramerate(Minecraft minecraft, int vanillaLimit) {
        AvelConfig settings = this.config.get();
        this.capFramerate = vanillaLimit;
        if (!limitsActive()) return this.capFramerate;
        if (minecraft.getOverlay() == null) throttleWhenIdle(minecraft, settings);
        if (settings.get(AvelConfig.ADAPTIVE_FRAME_PACING)) {
            paceToTarget(minecraft.getWindow(), settings.get(AvelConfig.FRAME_PACING_TARGET_FPS));
        }
        return this.capFramerate;
    }

    public boolean shouldRenderWorld(Minecraft minecraft) {
        return !limitsActive() || !this.config.get().get(AvelConfig.BACKGROUND_THROTTLING) || !isMinimized(minecraft.getWindow());
    }

    private boolean limitsActive() {
        return this.isPackActive.getAsBoolean() || this.config.get().get(AvelConfig.FRAME_PACING_WITHOUT_SHADERS);
    }

    public long pacedFrameNanos() {
        if (this.capFramerate >= VANILLA_UNLIMITED_FRAMERATE) return UNPACED;
        return NANOS_PER_SECOND / this.capFramerate;
    }

    public long targetFrameNanos(Window window) {
        int targetFps = this.config.get().get(AvelConfig.FRAME_PACING_TARGET_FPS);
        int framerate = targetFps > AvelConfig.MONITOR_FRAME_PACING_TARGET ? targetFps : monitorRefreshRate(window);
        if (framerate == UNKNOWN_REFRESH_RATE) return UNPACED;
        return Math.max(NANOS_PER_SECOND / framerate, pacedFrameNanos());
    }

    public void recordClientTicks(int ticks) {
        this.clientTicksThisFrame = ticks;
    }

    public boolean hasTickedThisFrame() {
        return this.clientTicksThisFrame > 0;
    }

    private void throttleWhenIdle(Minecraft minecraft, AvelConfig settings) {
        if (settings.get(AvelConfig.BACKGROUND_THROTTLING) && isInBackground(minecraft)) {
            lowerCapTo(settings.get(AvelConfig.BACKGROUND_FPS));
        }
        if (settings.get(AvelConfig.MENU_THROTTLING) && isPausedOrLoading(minecraft)) {
            lowerCapTo(settings.get(AvelConfig.MENU_FPS));
        }
    }

    private void paceToTarget(Window window, int targetFps) {
        if (targetFps == AvelConfig.BOOSTED_MONITOR_FRAME_PACING_TARGET) {
            lowerCapTo(Math.round(monitorRefreshRate(window) * BOOSTED_MONITOR_FACTOR));
        } else if (targetFps == AvelConfig.MONITOR_FRAME_PACING_TARGET) {
            lowerCapTo(monitorRefreshRate(window));
        } else {
            lowerCapTo(targetFps);
        }
    }

    private void lowerCapTo(int framerate) {
        if (framerate < this.capFramerate) this.capFramerate = framerate;
    }

    private int monitorRefreshRate(Window window) {
        long now = ChaosClock.nanos();
        if (now - this.nextMonitorCheckNanos >= 0) {
            this.monitorRefreshRate = queryMonitorRefreshRate(window);
            this.nextMonitorCheckNanos = now + MONITOR_RECHECK_NANOS;
        }
        return this.monitorRefreshRate;
    }

    private static int queryMonitorRefreshRate(Window window) {
        Monitor monitor = window.findBestMonitor();
        if (monitor == null) return UNKNOWN_REFRESH_RATE;
        //#if MC >= 26.3
        //$$ int refreshRate = Math.round(monitor.currentMode().getRefreshRate());
        //#else
        int refreshRate = monitor.getCurrentMode().getRefreshRate();
        //#endif
        return refreshRate > 0 ? refreshRate : UNKNOWN_REFRESH_RATE;
    }

    private static boolean isInBackground(Minecraft minecraft) {
        return !minecraft.isWindowActive() || isMinimized(minecraft.getWindow());
    }

    private static boolean isMinimized(Window window) {
        //#if MC >= 26.3
        //$$ return window.isIconified();
        //#else
        return GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
        //#endif
    }

    private static boolean isPausedOrLoading(Minecraft minecraft) {
        return isPaused(minecraft) || isLoading(minecraft);
    }

    private static boolean isPaused(Minecraft minecraft) {
        //#if MC >= 26.3
        //$$ return minecraft.isPaused() || minecraft.screen instanceof PauseScreen;
        //#else
        return minecraft.isPaused() || minecraft.screen instanceof PauseScreen;
        //#endif
    }

    private static boolean isLoading(Minecraft minecraft) {
        boolean hasNoWorldYet = minecraft.level == null || minecraft.player == null;
        //#if MC >= 26.3
        //$$ return hasNoWorldYet || minecraft.screen instanceof LevelLoadingScreen;
        //#else
        return hasNoWorldYet || minecraft.screen instanceof ReceivingLevelScreen;
        //#endif
    }
}
