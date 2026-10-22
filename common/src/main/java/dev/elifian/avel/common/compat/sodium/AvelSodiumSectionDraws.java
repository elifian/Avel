package dev.elifian.avel.common.compat.sodium;

import dev.elifian.avel.common.api.chunk.AvelChunkTransform;
import dev.elifian.avel.common.runtime.chunk.AvelChunkDrawTransform;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
//#if MC >= 26.3
//$$ import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
//#elseif MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
//#else
//$$ import me.jellysquid.mods.sodium.client.gl.device.MultiDrawBatch;
//#endif
import net.minecraft.core.SectionPos;

public final class AvelSodiumSectionDraws {
    private static final Map<MultiDrawBatch, SectionStarts> STARTS_BY_BATCH = new WeakHashMap<>();
    private static final List<AvelChunkTransform> TRANSFORMS = new ArrayList<>();
    private static SectionStarts fillingStarts;

    private AvelSodiumSectionDraws() {
    }

    public static void beginFill(MultiDrawBatch batch) {
        if (!AvelChunkDrawTransform.hasSectionProviders()) {
            fillingStarts = null;
            STARTS_BY_BATCH.remove(batch);
            return;
        }
        fillingStarts = STARTS_BY_BATCH.computeIfAbsent(batch, ignored -> new SectionStarts());
        fillingStarts.clear();
    }

    public static void sectionStarts(int firstCommand, int chunkX, int chunkY, int chunkZ) {
        if (fillingStarts != null) fillingStarts.add(SectionPos.asLong(chunkX, chunkY, chunkZ), firstCommand);
    }

    public static boolean drawTransformed(MultiDrawBatch batch, int commandCount, RunDrawer drawer) {
//#if MC >= 26.3
        //$$ if (!AvelChunkDrawTransform.hasSectionProviders() || !AvelSodiumTerrain.isPackProgramBound()) {
//#else
        if (!AvelChunkDrawTransform.hasSectionProviders() || !AvelSodiumProgramTakeover.isPackProgramBound()) {
//#endif
            return false;
        }
        SectionStarts starts = STARTS_BY_BATCH.get(batch);
        if (starts == null) {
            refillNextFrame(batch);
            return false;
        }
        if (starts.isEmpty() || !collectTransforms(starts)) {
            return false;
        }
        try {
            int runStart = 0;
            for (int section = 1; section <= starts.size(); section++) {
                boolean isRunEnd = section == starts.size() || TRANSFORMS.get(section) != TRANSFORMS.get(runStart);
                if (isRunEnd) {
                    int first = starts.firstCommand(runStart);
                    int end = section == starts.size() ? commandCount : starts.firstCommand(section);
                    if (end > first) {
//#if MC >= 26.3
                        //$$ AvelSodiumTerrain.selectSectionTransform(TRANSFORMS.get(runStart));
//#else
                        AvelSodiumProgramTakeover.selectSectionTransform(TRANSFORMS.get(runStart));
//#endif
                        drawer.draw(first, end - first);
                    }
                    runStart = section;
                }
            }
        } finally {
//#if MC >= 26.3
            //$$ AvelSodiumTerrain.selectSectionTransform(null);
//#else
            AvelSodiumProgramTakeover.selectSectionTransform(null);
//#endif
        }
        return true;
    }

    private static void refillNextFrame(MultiDrawBatch batch) {
        //#if MC >= 1.21.1
        batch.isFilled = false;
        //#endif
    }

    private static boolean collectTransforms(SectionStarts starts) {
        TRANSFORMS.clear();
        boolean isAnyTransformed = false;
        for (int section = 0; section < starts.size(); section++) {
            long position = starts.section(section);
            AvelChunkTransform transform = AvelChunkDrawTransform.sectionTransformAt(SectionPos.x(position), SectionPos.y(position), SectionPos.z(position));
            TRANSFORMS.add(transform);
            isAnyTransformed |= transform != null;
        }
        return isAnyTransformed;
    }

    @FunctionalInterface
    public interface RunDrawer {
        void draw(int firstCommand, int commandCount);
    }

    private static final class SectionStarts {
        private final LongArrayList sections = new LongArrayList();
        private final IntArrayList firstCommands = new IntArrayList();

        void add(long section, int firstCommand) {
            this.sections.add(section);
            this.firstCommands.add(firstCommand);
        }

        void clear() {
            this.sections.clear();
            this.firstCommands.clear();
        }

        boolean isEmpty() {
            return this.sections.isEmpty();
        }

        int size() {
            return this.sections.size();
        }

        long section(int index) {
            return this.sections.getLong(index);
        }

        int firstCommand(int index) {
            return this.firstCommands.getInt(index);
        }
    }
}
