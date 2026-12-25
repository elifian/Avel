package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/**
 * Horizontal camera distances over which vanilla terrain dithers out so foreign scene geometry shows through, the
 * columns vanilla has not meshed yet, which the fade leaves to that geometry, and the reach of the drawn world. The fade
 * runs on frames after one where a geometry source drew into the scene. Render thread only.
 */
public final class AvelVanillaFade implements AutoCloseable {
    private static final float BLOCKS_PER_CHUNK = 16.0f;
    private static final float START_RATIO = 0.8f;

    private final AvelVanillaColumns columns;
    private final IntSupplier foreignReach;
    private boolean drewForeignSceneGeometry;

    /** @param foreignReach block distance the foreign scene geometry is already drawn to */
    public AvelVanillaFade(ChaosGpuExecutor executor, IntSupplier foreignReach) {
        this.columns = new AvelVanillaColumns(executor);
        this.foreignReach = foreignReach;
    }

    public static float end() {
        return Minecraft.getInstance().options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK;
    }

    public static float start() {
        return end() * START_RATIO;
    }

    /** Set by the owner of the geometry depths when it clears them at frame start: whether one was drawn into the scene. */
    public void setDrewForeignSceneGeometry(boolean drewForeignSceneGeometry) {
        this.drewForeignSceneGeometry = drewForeignSceneGeometry;
    }

    public boolean drewForeignSceneGeometry() {
        return this.drewForeignSceneGeometry;
    }

    /**
     * Writes the fade distances of this frame, zero when nothing fades, and the world reach, and updates the unmeshed
     * columns while it fades.
     */
    public void writeFrame(AvelFrameWriter frame, ClientLevel level, Vec3 camera) {
        boolean fades = this.drewForeignSceneGeometry;
        frame.scalar("avelVanillaFadeStart", fades ? start() : 0.0f);
        frame.scalar("avelVanillaFadeEnd", fades ? end() : 0.0f);
        float loadedReach = loadedReach(level, camera);
        frame.scalar("avelWorldReach", fades ? Math.max(loadedReach, this.foreignReach.getAsInt()) : loadedReach);
        if (fades) this.columns.update(level, camera);
    }

    /**
     * Horizontal block distance from the camera to the nearest column inside the render distance that cannot be drawn,
     * at most the render distance. A column is meshed only once it and its eight neighbours are loaded, so a chunk the
     * client lacks (past a server's view distance, or still on its way) leaves its 3x3 block of columns bare.
     */
    private static float loadedReach(ClientLevel level, Vec3 camera) {
        int renderDistance = Minecraft.getInstance().options.getEffectiveRenderDistance();
        double reach = renderDistance * BLOCKS_PER_CHUNK;
        ClientChunkCache chunks = level.getChunkSource();
        int centerX = SectionPos.posToSectionCoord(camera.x);
        int centerZ = SectionPos.posToSectionCoord(camera.z);
        int radius = renderDistance + 1;
        for (int z = centerZ - radius; z <= centerZ + radius; z++) {
            double dz = Math.max(Math.max(SectionPos.sectionToBlockCoord(z - 1) - camera.z, camera.z - SectionPos.sectionToBlockCoord(z + 2)), 0.0);
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                if (chunks.hasChunk(x, z)) continue;
                double dx = Math.max(Math.max(SectionPos.sectionToBlockCoord(x - 1) - camera.x, camera.x - SectionPos.sectionToBlockCoord(x + 2)), 0.0);
                reach = Math.min(reach, Math.sqrt(dx * dx + dz * dz));
            }
        }
        return (float) reach;
    }

    public AvelVanillaColumns columns() {
        return this.columns;
    }

    @Override
    public void close() {
        this.columns.close();
    }
}
