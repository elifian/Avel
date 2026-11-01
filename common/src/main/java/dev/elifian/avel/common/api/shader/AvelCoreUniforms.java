package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//#endif

/** Values of the {@code AvslUniforms} block of one core shader; unset members keep their defaults from the file. Use it on the render thread. */
@ChaosApi.Since("0.1.0")
public interface AvelCoreUniforms {
    ResourceLocation shader();

    /** std140 members in declaration order, read from the shader file; empty while the file is missing or has errors. */
    List<AvelCoreUniform> layout();

    /** Byte size of the std140 block, at least 16. */
    int size();

    /** Sets a float or vector uniform; throws if the shader declares no such member or the value count differs. */
    void set(String name, float... values);

    /** Sets an int or ivec uniform; throws if the shader declares no such member or the value count differs. */
    void setInt(String name, int... values);

    /** Writes the block in native byte order, starting at the buffer position without moving it. */
    void write(ByteBuffer buffer);

    //#if MC >= 26.3
    //$$ /** Uploads the current values for this frame and returns the slice to bind as {@code AvslUniforms} in your own render pass. */
    //$$ GpuBufferSlice slice();
    //#endif
}
