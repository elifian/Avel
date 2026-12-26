package dev.elifian.avel.common.runtime.shadow;

import dev.elifian.avel.common.AvelChaosLib;
import dev.elifian.chaoslib.common.engine.block.ChaosBlockEntityVisuals;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Block entities of sections the terrain has no mesh for yet, taken from their chunk. The camera compiles only
 * sections it sees, so a section behind the player after a teleport or join has no renderer list for the shadow.
 * A section keeps its list until the level marks it dirty or it gets a mesh; render thread.
 */
public final class AvelUnmeshedBlockEntities {
    private static final BlockEntity[] NONE = new BlockEntity[0];
    private static final Long2ObjectOpenHashMap<BlockEntity[]> SECTIONS = new Long2ObjectOpenHashMap<>();

    private static ClientLevel level;

    private AvelUnmeshedBlockEntities() {
    }

    public static void forEach(ClientLevel sectionLevel, int x, int y, int z, Consumer<BlockEntity> action) {
        if (sectionLevel != level) track(sectionLevel);
        long key = SectionPos.asLong(x, y, z);
        BlockEntity[] blockEntities = SECTIONS.get(key);
        if (blockEntities == null) {
            LevelChunk chunk = sectionLevel.getChunkSource().getChunk(x, z, false);
            if (chunk == null) return;
            blockEntities = collect(chunk, y);
            SECTIONS.put(key, blockEntities);
        }
        for (BlockEntity blockEntity : blockEntities) {
            if (!blockEntity.isRemoved()) action.accept(blockEntity);
        }
    }

    public static void forgetLevel() {
        track(null);
    }

    private static void track(ClientLevel sectionLevel) {
        SECTIONS.clear();
        level = sectionLevel;
    }

    /** The section changed, or got a mesh whose renderer list now stands for it. */
    public static void forget(int x, int y, int z) {
        if (!SECTIONS.isEmpty()) SECTIONS.remove(SectionPos.asLong(x, y, z));
    }

    /** Takes block entities ChaosLib draws whole out, as its section compiler hook does for meshed sections. */
    private static BlockEntity[] collect(LevelChunk chunk, int sectionY) {
        boolean leavesEngineBlockEntities = AvelChaosLib.isPresent();
        List<BlockEntity> blockEntities = new ArrayList<>();
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (SectionPos.blockToSectionCoord(blockEntity.getBlockPos().getY()) != sectionY) continue;
            if (leavesEngineBlockEntities && ChaosBlockEntityVisuals.replacesRenderer(blockEntity)) continue;
            blockEntities.add(blockEntity);
        }
        return blockEntities.toArray(NONE);
    }
}
