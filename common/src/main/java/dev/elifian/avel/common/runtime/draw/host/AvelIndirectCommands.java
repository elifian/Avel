//#file-if MC >= 26.3
package dev.elifian.avel.common.runtime.draw.host;

import java.nio.ByteBuffer;
import net.minecraft.client.renderer.DynamicGpuData;
import org.lwjgl.system.MemoryUtil;

public final class AvelIndirectCommands {
    private static ByteBuffer staging = ByteBuffer.allocateDirect(0);
    private static long address = MemoryUtil.memAddress(staging);
    private static long cursor;
    private static int stride;

    private AvelIndirectCommands() {
    }

    public static void begin(int count, int commandStride) {
        long bytes = (long) count * commandStride;
        if (staging.capacity() < bytes) {
            staging = ByteBuffer.allocateDirect((int) Math.max(bytes, 2L * staging.capacity()));
            address = MemoryUtil.memAddress(staging);
        }
        cursor = address;
        stride = commandStride;
    }

    public static void add(DynamicGpuData.IndexedDraw draw) {
        MemoryUtil.memPutInt(cursor, draw.indexCount());
        MemoryUtil.memPutInt(cursor + Integer.BYTES, draw.instanceCount());
        MemoryUtil.memPutInt(cursor + 2 * Integer.BYTES, draw.firstIndex());
        MemoryUtil.memPutInt(cursor + 3 * Integer.BYTES, draw.baseVertex());
        MemoryUtil.memPutInt(cursor + 4 * Integer.BYTES, draw.baseInstance());
        cursor += stride;
    }

    public static void copyTo(ByteBuffer target) {
        MemoryUtil.memCopy(address, MemoryUtil.memAddress(target), cursor - address);
    }

    public static void copyPrefixTo(ByteBuffer target, int bytes) {
        MemoryUtil.memCopy(address, MemoryUtil.memAddress(target), bytes);
    }
}
