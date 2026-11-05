package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.compat.chaoslib.AvelChaosLib;
import dev.elifian.avel.common.compat.chaoslib.AvelChaosMovedBlocks;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.nio.ByteBuffer;
import net.minecraft.client.multiplayer.ClientLevel;
import org.lwjgl.system.MemoryUtil;

public final class AvelMovedBlocks implements AutoCloseable {
    private static final int RING_SIZE = 128;
    private static final int RING_MASK = RING_SIZE - 1;
    private static final int TEXEL_BYTES = 4;
    private static final int SLAB_TEXELS = RING_SIZE * RING_SIZE;
    private static final int SLAB_BYTES = SLAB_TEXELS * TEXEL_BYTES;
    private static final int OCCUPIED = 0xFF000000;
    private static final int EMPTY = 0;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture texture;
    private final ByteBuffer texels = MemoryUtil.memCalloc(RING_SIZE * SLAB_BYTES);
    private final boolean[] dirtySlabs = new boolean[RING_SIZE];
    private final AvelChaosMovedBlocks source = AvelChaosLib.isPresent() ? new AvelChaosMovedBlocks() : null;
    private final AvelChaosMovedBlocks.BlockSink collector = this::collect;
    private LongArrayList blocks = new LongArrayList();
    private LongArrayList nextBlocks = new LongArrayList();

    public AvelMovedBlocks(ChaosGpuExecutor executor) {
        this.executor = executor;
        this.texture = executor.createTexture3D("avel_movedBlocks", ChaosGpuTextureFormat.RGBA8, RING_SIZE, RING_SIZE, RING_SIZE);
        executor.setSampler(this.texture, ChaosGpuSampler.NEAREST_REPEAT);
        executor.writeTexture3D(this.texture, 0, 0, 0, RING_SIZE, RING_SIZE, RING_SIZE, ChaosGpuTextureFormat.RGBA8, this.texels);
    }

    public ChaosGpuTexture texture() {
        return this.texture;
    }

    public void update(ClientLevel level, float partialTick) {
        if (this.source == null) return;
        this.nextBlocks.clear();
        this.source.forEach(level, partialTick, this.collector);
        if (this.nextBlocks.equals(this.blocks)) return;
        clear(this.blocks);
        fill(this.nextBlocks);
        LongArrayList previous = this.blocks;
        this.blocks = this.nextBlocks;
        this.nextBlocks = previous;
        uploadDirtySlabs();
    }

    private void collect(int x, int y, int z, int color) {
        int texel = ((z & RING_MASK) * RING_SIZE + (y & RING_MASK)) * RING_SIZE + (x & RING_MASK);
        long block = (long) texel << Integer.SIZE | Integer.toUnsignedLong(rgba(color));
        int count = this.nextBlocks.size();
        if (count == 0 || this.nextBlocks.getLong(count - 1) != block) this.nextBlocks.add(block);
    }

    private static int rgba(int color) {
        return OCCUPIED | (color & 0xFF) << 16 | color & 0xFF00 | color >>> 16 & 0xFF;
    }

    private void clear(LongArrayList blocks) {
        for (int i = 0; i < blocks.size(); i++) write((int) (blocks.getLong(i) >>> Integer.SIZE), EMPTY);
    }

    private void fill(LongArrayList blocks) {
        for (int i = 0; i < blocks.size(); i++) {
            long block = blocks.getLong(i);
            write((int) (block >>> Integer.SIZE), (int) block);
        }
    }

    private void write(int texel, int rgba) {
        this.texels.putInt(texel * TEXEL_BYTES, rgba);
        this.dirtySlabs[texel / SLAB_TEXELS] = true;
    }

    private void uploadDirtySlabs() {
        int slab = 0;
        while (slab < RING_SIZE) {
            if (!this.dirtySlabs[slab]) {
                slab++;
                continue;
            }
            int first = slab;
            while (slab < RING_SIZE && this.dirtySlabs[slab]) this.dirtySlabs[slab++] = false;
            int depth = slab - first;
            this.executor.writeTexture3D(this.texture, 0, 0, first, RING_SIZE, RING_SIZE, depth, ChaosGpuTextureFormat.RGBA8, this.texels.slice(first * SLAB_BYTES, depth * SLAB_BYTES));
        }
    }

    @Override
    public void close() {
        this.texture.close();
        MemoryUtil.memFree(this.texels);
    }
}
