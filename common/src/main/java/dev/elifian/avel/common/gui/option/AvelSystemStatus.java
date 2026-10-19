package dev.elifian.avel.common.gui.option;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ERROR;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SUCCESS;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.color;

import dev.elifian.avel.common.api.menu.AvelMenuColor;
import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors;
import dev.elifian.avel.common.profiler.sensor.AvelGpuSensors.Reading;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class AvelSystemStatus {
    private static final float PERCENT = 100.0f;
    private static final char RENDERER_DETAIL_SEPARATOR = '/';
    private static final char DRIVER_SEPARATOR = ' ';

    private AvelSystemStatus() {
    }

    public static Component packState() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        if (!AvelVideoSettings.get().areShadersEnabled()) return colored(text("shaders_off"), MUTED);
        AvelLoadingStatus loading = manager.loadingStatus();
        if (loading != null) {
            MutableComponent loadingText = loading.isCounted() ? text("loading.progress", Math.round(loading.completedFraction() * PERCENT)) : text("loading");
            return colored(loadingText, ACCENT);
        }
        List<String> problems = manager.lastProblems();
        if (!problems.isEmpty()) return colored(text("problems", problems.size()), ERROR);
        return manager.loadedPack() == null ? colored(text("not_loaded"), MUTED) : colored(text("active"), SUCCESS);
    }

    public static String gpuName() {
        String renderer = ChaosGpu.executor().renderer();
        int detailStart = renderer.indexOf(RENDERER_DETAIL_SEPARATOR);
        return detailStart < 0 ? renderer : renderer.substring(0, detailStart);
    }

    public static Component api() {
        return text("api." + ChaosGpu.executor().name());
    }

    public static Component driver() {
        String version = ChaosGpu.executor().version();
        return text("driver", version.substring(version.lastIndexOf(DRIVER_SEPARATOR) + 1));
    }

    public static List<Component> sensors() {
        Reading reading = AvelGpuSensors.latest();
        List<Component> lines = new ArrayList<>();
        if (reading.load() != AvelGpuSensors.UNAVAILABLE) lines.add(text("load", reading.load()));
        if (reading.temperature() != AvelGpuSensors.UNAVAILABLE) lines.add(text("temperature", reading.temperature()));
        if (reading.hotspot() != AvelGpuSensors.UNAVAILABLE) lines.add(text("hotspot", reading.hotspot()));
        return lines;
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("avel.status." + key, args);
    }

    private static Component colored(MutableComponent text, AvelMenuColor paletteColor) {
        return text.withStyle(style -> style.withColor(color(paletteColor)));
    }
}
