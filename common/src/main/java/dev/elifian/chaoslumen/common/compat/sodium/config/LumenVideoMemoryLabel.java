package dev.elifian.chaoslumen.common.compat.sodium.config;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import org.lwjgl.opengl.ATIMeminfo;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.NVXGPUMemoryInfo;

public final class LumenVideoMemoryLabel {
    private static final float KILOBYTES_PER_GIGABYTE = 1024.0f * 1024.0f;
    private static final int ATI_MEMINFO_VALUES = 4;

    private LumenVideoMemoryLabel() {
    }

    public static Component current() {
        GLCapabilities capabilities = GL.getCapabilities();
        if (capabilities.GL_NVX_gpu_memory_info) {
            int totalKilobytes = GL11.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX);
            int freeKilobytes = GL11.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX);
            return Component.translatable("chaoslumen.video.video_memory.used",
                    gigabytes(totalKilobytes - freeKilobytes), gigabytes(totalKilobytes));
        }
        if (capabilities.GL_ATI_meminfo) {
            int[] textureMemory = new int[ATI_MEMINFO_VALUES];
            GL11.glGetIntegerv(ATIMeminfo.GL_TEXTURE_FREE_MEMORY_ATI, textureMemory);
            return Component.translatable("chaoslumen.video.video_memory.free", gigabytes(textureMemory[0]));
        }
        return Component.translatable("chaoslumen.video.video_memory.unavailable");
    }

    private static String gigabytes(int kilobytes) {
        return String.format(Locale.ROOT, "%.1f", kilobytes / KILOBYTES_PER_GIGABYTE);
    }
}
