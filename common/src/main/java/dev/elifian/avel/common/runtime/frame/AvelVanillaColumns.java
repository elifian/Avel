package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

/**
 * Ring of chunk columns whose sections vanilla terrain has all meshed, indexed by world chunk coordinates modulo {@link #RING_SIZE}.
 * Foreign scene geometry hides only behind these columns, so unloaded or unlit chunks inside the render distance show it instead of a hole.
 */
public final class AvelVanillaColumns implements AutoCloseable {
    private static final int RING_SIZE = 128;
    public static final int RING_MASK = RING_SIZE - 1;
    private static final int MAX_RADIUS = RING_SIZE / 2 - 1;
    private static final int RECHECK_PERIOD = 8;
    private static final byte MESHED = (byte) 0xFF;
    private static final byte MISSING = 0;
    private static final long NO_COLUMN = Long.MIN_VALUE;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture texture;
    private final ByteBuffer meshed = MemoryUtil.memCalloc(RING_SIZE * RING_SIZE);
    private final long[] columns = new long[RING_SIZE * RING_SIZE];
    private int frame;
    private float nearestMissingDistance = Float.POSITIVE_INFINITY;

    public AvelVanillaColumns(ChaosGpuExecutor executor) {
        this.executor = executor;
        this.texture = executor.createTexture2D("avel_vanillaColumns", ChaosGpuTextureFormat.R8, RING_SIZE, RING_SIZE, 1);
        executor.setSampler(this.texture, ChaosGpuSampler.NEAREST_REPEAT);
        Arrays.fill(this.columns, NO_COLUMN);
        upload();
    }

    public ChaosGpuTexture texture() {
        return this.texture;
    }

    /** Horizontal block distance from the camera to the closest column in the render distance that vanilla has not meshed. */
    public float nearestMissingDistance() {
        return this.nearestMissingDistance;
    }

    /** Rechecks unmeshed columns every frame and meshed ones every {@link #RECHECK_PERIOD} frames. */
    public void update(ClientLevel level, Vec3 camera) {
        int radius = Math.min(Minecraft.getInstance().options.getEffectiveRenderDistance(), MAX_RADIUS);
        int centerX = SectionPos.posToSectionCoord(camera.x);
        int centerZ = SectionPos.posToSectionCoord(camera.z);
        int minSection = level.getMinSection();
        int sectionCount = level.getSectionsCount();
        int phase = this.frame++ % RECHECK_PERIOD;
        boolean changed = false;
        float nearestMissing = Float.POSITIVE_INFINITY;
        for (int z = centerZ - radius; z <= centerZ + radius; z++) {
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                int index = (z & RING_MASK) * RING_SIZE + (x & RING_MASK);
                long column = SectionPos.asLong(x, 0, z);
                boolean isKnownMeshed = this.columns[index] == column && this.meshed.get(index) == MESHED;
                if (isKnownMeshed && index % RECHECK_PERIOD != phase) continue;
                byte state = isMeshed(x, z, minSection, sectionCount) ? MESHED : MISSING;
                changed |= this.columns[index] != column || this.meshed.get(index) != state;
                this.columns[index] = column;
                this.meshed.put(index, state);
                if (state == MISSING) nearestMissing = Math.min(nearestMissing, distance(camera, x, z));
            }
        }
        this.nearestMissingDistance = nearestMissing;
        if (changed) upload();
    }

    private static float distance(Vec3 camera, int x, int z) {
        double dx = Math.max(Math.max(SectionPos.sectionToBlockCoord(x) - camera.x, camera.x - SectionPos.sectionToBlockCoord(x + 1)), 0.0);
        double dz = Math.max(Math.max(SectionPos.sectionToBlockCoord(z) - camera.z, camera.z - SectionPos.sectionToBlockCoord(z + 1)), 0.0);
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private static boolean isMeshed(int x, int z, int minSection, int sectionCount) {
        for (int y = minSection; y < minSection + sectionCount; y++) {
            if (!AvelSodiumCompat.isSectionMeshed(x, y, z)) return false;
        }
        return true;
    }

    private void upload() {
        this.executor.writeTexture2D(this.texture, 0, 0, RING_SIZE, RING_SIZE, ChaosGpuTextureFormat.R8, this.meshed);
    }

    @Override
    public void close() {
        this.texture.close();
        MemoryUtil.memFree(this.meshed);
    }
}
