//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.engine_room.flywheel.backend.gl.TextureBuffer;
import dev.engine_room.flywheel.backend.gl.buffer.Buffer;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL45C;

/**
 * Last frame's data of one Flywheel instance buffer (an indirect group's object storage or an instancing instancer's buffer)
 * at this frame's slots, so pack programs can run an instance's vertex code with the transform it was drawn with a frame ago.
 * Before Flywheel uploads this frame's instances the mirror takes the buffer as it was drawn and moves the data of instances
 * Flywheel relocated to their new slots; after the upload, slots of instances added this frame take their current data, so
 * they start at rest. Render thread only.
 */
public final class AvelFlywheelPreviousInstances {
    public static final String PROFILE_SCOPE = "Flywheel previous instances";
    static final String STORAGE_BLOCK = "AvelFlwPreviousInstances";
    static final String STORAGE_ARRAY = "avel_flwPreviousInstanceWords";
    static final String SAMPLER = "avel_flwPreviousInstanceTexels";
    /** Flywheel's own samplers stop at unit 9. */
    static final int INSTANCED_UNIT = 10;
    /** Flywheel's instance storage binding in indirect programs. */
    static final int INSTANCE_BINDING = 1;
    private static final boolean HAS_DIRECT_STATE_ACCESS = GL.getCapabilities().glCopyNamedBufferSubData != 0L;
    /** Indirect draws bind object storage by buffer id; maps it to the mirror. */
    private static final Int2IntOpenHashMap INDIRECT_MIRRORS = new Int2IntOpenHashMap();

    private final boolean isIndirect;
    private int buffer;
    private long capacity;
    private int source;
    private TextureBuffer texels;

    private AvelFlywheelPreviousInstances(boolean isIndirect) {
        this.isIndirect = isIndirect;
    }

    public static AvelFlywheelPreviousInstances indirect() {
        return new AvelFlywheelPreviousInstances(true);
    }

    public static AvelFlywheelPreviousInstances instanced() {
        return new AvelFlywheelPreviousInstances(false);
    }

    /** Makes compute writes of Flywheel's staging flush visible to the copies of {@link #copySlots}. */
    public static void afterIndirectUpload() {
        if (AvelWorld.isInstalled()) GL42.glMemoryBarrier(GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    /** Mirrors {@code source} from now on; the mirror keeps its contents only while it holds {@code capacity} bytes. */
    public void mirror(int source, long capacity) {
        if (capacity > this.capacity) {
            if (this.buffer != 0) GlStateManager._glDeleteBuffers(this.buffer);
            this.buffer = Buffer.IMPL.create();
            Buffer.IMPL.data(this.buffer, capacity, 0L, GL15.GL_STREAM_COPY);
            this.capacity = capacity;
        }
        if (this.isIndirect) {
            if (this.source != source) INDIRECT_MIRRORS.remove(this.source);
            INDIRECT_MIRRORS.put(source, this.buffer);
        }
        this.source = source;
    }

    public void copy(long sourceOffset, long offset, long bytes) {
        if (bytes <= 0) return;
        if (HAS_DIRECT_STATE_ACCESS) {
            GL45C.glCopyNamedBufferSubData(this.source, this.buffer, sourceOffset, offset, bytes);
            return;
        }
        GlStateManager._glBindBuffer(GL31.GL_COPY_READ_BUFFER, this.source);
        GlStateManager._glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, this.buffer);
        GL31.glCopyBufferSubData(GL31.GL_COPY_READ_BUFFER, GL31.GL_COPY_WRITE_BUFFER, sourceOffset, offset, bytes);
        GlStateManager._glBindBuffer(GL31.GL_COPY_READ_BUFFER, 0);
        GlStateManager._glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
    }

    /**
     * Copies instances of {@code stride} bytes from source slots to mirror slots, each packed as {@code to << 32 | from};
     * runs of consecutive slots go in one copy. Clears {@code slots}.
     */
    public void copySlots(LongArrayList slots, long stride) {
        if (slots.isEmpty()) return;
        LongArrays.unstableSort(slots.elements(), 0, slots.size());
        long runStart = slots.getLong(0);
        int runLength = 1;
        for (int i = 1; i < slots.size(); i++) {
            long slot = slots.getLong(i);
            if (slot == runStart + runLength * ((1L << 32) + 1L)) {
                runLength++;
                continue;
            }
            copyRun(runStart, runLength, stride);
            runStart = slot;
            runLength = 1;
        }
        copyRun(runStart, runLength, stride);
        slots.clear();
    }

    private void copyRun(long start, int length, long stride) {
        copy((start & 0xFFFFFFFFL) * stride, (start >>> 32) * stride, length * stride);
    }

    static void bindIndirect(int binding, int instanceBuffer) {
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, binding, INDIRECT_MIRRORS.getOrDefault(instanceBuffer, instanceBuffer));
    }

    /** Called right after Flywheel binds the instancer's buffer to its instance texture. */
    public void bindInstanced(int instanceBuffer) {
        if (this.texels == null) this.texels = new TextureBuffer();
        int activeTexture = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + INSTANCED_UNIT);
        this.texels.bind(this.buffer != 0 ? this.buffer : instanceBuffer);
        GlStateManager._activeTexture(activeTexture);
    }

    public void delete() {
        if (this.isIndirect) INDIRECT_MIRRORS.remove(this.source);
        if (this.buffer != 0) GlStateManager._glDeleteBuffers(this.buffer);
        if (this.texels != null) this.texels.delete();
        this.buffer = 0;
        this.capacity = 0;
        this.texels = null;
    }
}
