package dev.elifian.avel.common.gui.option;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.util.Locale;
import net.minecraft.network.chat.Component;

public final class AvelVideoMemoryLabel {
    public static final float UNKNOWN_FRACTION = -1.0f;
    private static final float BYTES_PER_GIGABYTE = 1024.0f * 1024.0f * 1024.0f;

    private AvelVideoMemoryLabel() {
    }

    public static Component current() {
        ChaosGpuExecutor executor = ChaosGpu.executor();
        long totalBytes = executor.videoMemoryTotalBytes();
        long freeBytes = executor.videoMemoryFreeBytes();
        if (totalBytes > 0L && freeBytes >= 0L) {
            return Component.translatable("avel.video.video_memory.used", gigabytes(totalBytes - freeBytes), gigabytes(totalBytes));
        }
        if (freeBytes >= 0L) return Component.translatable("avel.video.video_memory.free", gigabytes(freeBytes));
        return Component.translatable("avel.video.video_memory.unavailable");
    }

    public static float usedFraction() {
        ChaosGpuExecutor executor = ChaosGpu.executor();
        long totalBytes = executor.videoMemoryTotalBytes();
        long freeBytes = executor.videoMemoryFreeBytes();
        return totalBytes > 0L && freeBytes >= 0L ? (float) (totalBytes - freeBytes) / totalBytes : UNKNOWN_FRACTION;
    }

    private static String gigabytes(long bytes) {
        return String.format(Locale.ROOT, "%.1f", bytes / BYTES_PER_GIGABYTE);
    }
}
