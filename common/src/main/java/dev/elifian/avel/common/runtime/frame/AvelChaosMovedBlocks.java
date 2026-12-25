package dev.elifian.avel.common.runtime.frame;

import dev.elifian.chaoslib.common.engine.ChaosEngine;
import dev.elifian.chaoslib.common.engine.ChaosEngineSpaces;
import dev.elifian.chaoslib.common.engine.block.ChaosRetainedWorldIndex;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4d;
import org.joml.Vector3d;

public final class AvelChaosMovedBlocks {
    private static final double[] SUBCELL_OFFSETS = {0.25, 0.75};

    private final Matrix4d storageToWorld = new Matrix4d();
    private final Vector3d world = new Vector3d();
    private final BlockPos.MutableBlockPos storagePos = new BlockPos.MutableBlockPos();

    public void forEach(ClientLevel level, float partialTick, BlockSink sink) {
        ChaosRetainedWorldIndex index = ChaosEngine.getRetainedIndex();
        if (index == null) return;
        index.forEachMovedBlockerSection((section, positions, occlusions) -> {
            if (!ChaosEngineSpaces.storageToWorld(level, SectionPos.x(section), SectionPos.y(section), SectionPos.z(section), partialTick, this.storageToWorld)) {
                return;
            }
            for (long position : positions) this.accept(level, position, sink);
        });
    }

    private void accept(ClientLevel level, long position, BlockSink sink) {
        this.storagePos.set(position);
        int color = level.getBlockState(this.storagePos).getMapColor(level, this.storagePos).col;
        for (double offsetX : SUBCELL_OFFSETS) {
            for (double offsetY : SUBCELL_OFFSETS) {
                for (double offsetZ : SUBCELL_OFFSETS) {
                    this.storageToWorld.transformPosition(this.world.set(this.storagePos.getX() + offsetX, this.storagePos.getY() + offsetY, this.storagePos.getZ() + offsetZ));
                    sink.accept(Mth.floor(this.world.x), Mth.floor(this.world.y), Mth.floor(this.world.z), color);
                }
            }
        }
    }

    @FunctionalInterface
    public interface BlockSink {
        void accept(int x, int y, int z, int color);
    }
}
