package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

/**
 * Ring of chunk columns that vanilla terrain has fully meshed and drew this frame, indexed by world chunk coordinates modulo {@link #RING_SIZE}.
 * Foreign scene geometry hides only behind these columns, so unloaded, unlit or culled chunks inside the render distance show it instead of a hole.
 */
public final class AvelVanillaColumns implements AutoCloseable {
    private static final int RING_SIZE = AvelFrameLayout.VANILLA_COLUMNS_RING_SIZE;
    private static final int RING_MASK = RING_SIZE - 1;
    private static final int MAX_RADIUS = RING_SIZE / 2 - 1;
    private static final int RECHECK_PERIOD = 8;
    private static final byte MESHED = (byte) 0xFF;
    private static final byte MISSING = 0;
    private static final long NO_COLUMN = Long.MIN_VALUE;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTexture texture;
    private final ByteBuffer meshed = MemoryUtil.memCalloc(RING_SIZE * RING_SIZE);
    private final long[] columns = new long[RING_SIZE * RING_SIZE];
    private final boolean[] built = new boolean[RING_SIZE * RING_SIZE];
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

    /**
     * Rechecks unmeshed columns every frame and meshed ones every {@link #RECHECK_PERIOD} frames; whether a meshed column was drawn is checked every frame,
     * since Sodium skips meshed sections its occlusion search reaches only through unmeshed ones, or that lie outside the view or the fog.
     */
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
                boolean isKnownBuilt = this.columns[index] == column && this.built[index];
                if (!isKnownBuilt || index % RECHECK_PERIOD == phase) {
                    this.columns[index] = column;
                    this.built[index] = isMeshed(level, x, z, minSection, sectionCount);
                }
                if (!this.built[index]) nearestMissing = Math.min(nearestMissing, distance(camera, x, z));
                byte state = this.built[index] && isDrawn(level, x, z) ? MESHED : MISSING;
                changed |= this.meshed.get(index) != state;
                this.meshed.put(index, state);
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

    /**
     * Whether the surface section at the column center and every section the visibility search reached are meshed. Sections it never
     * reached, such as closed caves, stay unmeshed for good and leave no hole; only a shadow pass has the backend mesh them.
     */
    private static boolean isMeshed(ClientLevel level, int x, int z, int minSection, int sectionCount) {
        AvelTerrainBackend backend = AvelWorld.terrainBackend();
        int minX = SectionPos.sectionToBlockCoord(x);
        int minZ = SectionPos.sectionToBlockCoord(z);
        int surface = SectionPos.blockToSectionCoord(surfaceHeight(level, minX, minZ) - 1);
        if (!backend.isSectionMeshed(x, Math.max(surface, minSection), z)) return false;
        for (int y = minSection; y < minSection + sectionCount; y++) {
            int minY = SectionPos.sectionToBlockCoord(y);
            if (!backend.isSectionMeshed(x, y, z) && backend.isColumnDrawn(minX, minZ, minY + 1, minY + SectionPos.SECTION_SIZE - 1)) return false;
        }
        return true;
    }

    /** Probes the sections around the surface at the column center: a column seen at all shows its surface. */
    private static boolean isDrawn(ClientLevel level, int x, int z) {
        int minX = SectionPos.sectionToBlockCoord(x);
        int minZ = SectionPos.sectionToBlockCoord(z);
        int surface = surfaceHeight(level, minX, minZ);
        return AvelWorld.terrainBackend().isColumnDrawn(minX, minZ, surface - SectionPos.SECTION_SIZE, surface);
    }

    private static int surfaceHeight(ClientLevel level, int minX, int minZ) {
        return level.getHeight(Heightmap.Types.WORLD_SURFACE, minX + 8, minZ + 8);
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
