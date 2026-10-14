package dev.elifian.chaoslumen.common.compat.sodium;

import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransform;
import dev.elifian.chaoslumen.common.runtime.chunk.LumenChunkDrawTransform;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.SectionPos;

public final class LumenSodiumSectionDraws {
    private static final Map<Object, SectionStarts> STARTS_BY_BATCH = new WeakHashMap<>();
    private static final List<LumenChunkTransform> TRANSFORMS = new ArrayList<>();

    private LumenSodiumSectionDraws() {
    }

    public static void beginFill(Object batch) {
        SectionStarts starts = STARTS_BY_BATCH.get(batch);
        if (starts != null) {
            starts.clear();
        }
    }

    public static void sectionStarts(Object batch, int firstCommand, int chunkX, int chunkY, int chunkZ) {
        STARTS_BY_BATCH.computeIfAbsent(batch, ignored -> new SectionStarts())
                .add(SectionPos.asLong(chunkX, chunkY, chunkZ), firstCommand);
    }

    public static boolean drawTransformed(Object batch, int commandCount, RunDrawer drawer) {
        SectionStarts starts = STARTS_BY_BATCH.get(batch);
        if (starts == null || starts.isEmpty() || !LumenSodiumProgramTakeover.isPackProgramBound()
                || !LumenChunkDrawTransform.hasSectionProviders() || !collectTransforms(starts)) {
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
                        LumenSodiumProgramTakeover.selectSectionTransform(TRANSFORMS.get(runStart));
                        drawer.draw(first, end - first);
                    }
                    runStart = section;
                }
            }
        } finally {
            LumenSodiumProgramTakeover.selectSectionTransform(null);
        }
        return true;
    }

    private static boolean collectTransforms(SectionStarts starts) {
        TRANSFORMS.clear();
        boolean isAnyTransformed = false;
        for (int section = 0; section < starts.size(); section++) {
            long position = starts.section(section);
            LumenChunkTransform transform = LumenChunkDrawTransform.sectionTransformAt(SectionPos.x(position),
                    SectionPos.y(position), SectionPos.z(position));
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
