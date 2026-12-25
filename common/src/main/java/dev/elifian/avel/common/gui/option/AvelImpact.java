package dev.elifian.avel.common.gui.option;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.core.screen.ChaosSettingsOption;
import dev.elifian.chaoslib.core.screen.ChaosTextEffects;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import oshi.SystemInfo;

public record AvelImpact(Level level, Load load) implements ChaosSettingsOption.Impact {
    public static final AvelImpact NONE = new AvelImpact(Level.NONE, null);

    public static AvelImpact low(Load load) {
        return new AvelImpact(Level.LOW, load);
    }

    public static AvelImpact medium(Load load) {
        return new AvelImpact(Level.MEDIUM, load);
    }

    public static AvelImpact high(Load load) {
        return new AvelImpact(Level.HIGH, load);
    }

    public static AvelImpact varies(Load load) {
        return new AvelImpact(Level.VARIES, load);
    }

    public static AvelImpact saves(Load load) {
        return new AvelImpact(Level.SAVES, load);
    }

    public Component label() {
        if (this.load == null) return Component.translatable("avel.video.impact.level_only", this.level.label());
        return Component.translatable("avel.video.impact", this.level.label(), this.load.label());
    }

    public enum Level {
        NONE(0x5EE85E),
        LOW(0xFFE04A),
        MEDIUM(0xFF9A3A),
        HIGH(0xFF3B30),
        VARIES(0xFF9A3A),
        SAVES(0x5EE85E);

        private final int color;

        Level(int color) {
            this.color = color;
        }

        Component label() {
            MutableComponent label = Component.translatable("avel.video.impact." + name().toLowerCase(Locale.ROOT)).withStyle(style -> style.withColor(this.color).withBold(this == MEDIUM || this == HIGH));
            return this == HIGH ? ChaosTextEffects.shaking(label) : label;
        }
    }

    public enum Load {
        GPU,
        CPU,
        GPU_CPU;

        Component label() {
            return switch (this) {
                case GPU -> chip(GPU, VendorColors.GPU);
                case CPU -> chip(CPU, VendorColors.cpu());
                case GPU_CPU -> Component.translatable("avel.video.impact.gpu_cpu", chip(GPU, VendorColors.GPU), chip(CPU, VendorColors.cpu()));
            };
        }

        private static Component chip(Load load, int color) {
            return ChaosTextEffects.chip(Component.translatable("avel.video.impact." + load.name().toLowerCase(Locale.ROOT)).withStyle(style -> style.withColor(color)));
        }
    }

    private static final class VendorColors {
        private static final int NVIDIA = 0x76B900;
        private static final int AMD = 0xED1C24;
        private static final int INTEL = 0x00C7FD;
        private static final int APPLE = 0xA2AAAD;
        private static final int OTHER = 0xFFFFFF;
        private static final int GPU = gpuColor();
        private static final CompletableFuture<Integer> CPU = CompletableFuture.supplyAsync(VendorColors::cpuColor).exceptionally(error -> OTHER);

        static int cpu() {
            return CPU.getNow(OTHER);
        }

        private static int gpuColor() {
            ChaosGpuExecutor executor = ChaosGpu.executor();
            return vendorColor(executor.vendor() + " " + executor.renderer());
        }

        private static int cpuColor() {
            return vendorColor(new SystemInfo().getHardware().getProcessor().getProcessorIdentifier().getVendor());
        }

        private static int vendorColor(String description) {
            String vendor = description.toLowerCase(Locale.ROOT);
            if (vendor.contains("nvidia")) return NVIDIA;
            if (vendor.contains("amd") || vendor.contains("ati ") || vendor.contains("radeon")) return AMD;
            if (vendor.contains("intel")) return INTEL;
            if (vendor.contains("apple")) return APPLE;
            return OTHER;
        }
    }
}
