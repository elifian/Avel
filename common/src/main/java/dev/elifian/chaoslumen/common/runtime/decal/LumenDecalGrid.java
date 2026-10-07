package dev.elifian.chaoslumen.common.runtime.decal;

import dev.elifian.chaoslumen.common.api.decal.LumenDecals;
import java.util.Arrays;
import java.util.List;

final class LumenDecalGrid {
    static final int CELL_SIZE = 4;
    static final int GRID_WIDTH = 24;
    static final int GRID_HEIGHT = 12;
    static final int CELL_COUNT = GRID_WIDTH * GRID_HEIGHT * GRID_WIDTH;
    static final int MAX_CELL_REFERENCES = 16384;
    static final int TEXELS_PER_DECAL = 5;
    static final int FLOATS_PER_TEXEL = 4;
    static final int REFERENCE_BASE_TEXEL = CELL_COUNT;
    static final int DECAL_BASE_TEXEL = REFERENCE_BASE_TEXEL + MAX_CELL_REFERENCES;
    static final int TOTAL_TEXELS = DECAL_BASE_TEXEL + LumenDecals.MAX_VISIBLE_DECALS * TEXELS_PER_DECAL;
    static final int GRID_SPAN_BLOCKS = GRID_WIDTH * CELL_SIZE;
    static final int GRID_HEIGHT_BLOCKS = GRID_HEIGHT * CELL_SIZE;

    private final float[] texels = new float[TOTAL_TEXELS * FLOATS_PER_TEXEL];
    private final int[] referencesPerCell = new int[CELL_COUNT];
    private final int[] nextReferenceOfCell = new int[CELL_COUNT];
    private int referenceCount;
    private int decalCount;

    float[] texels() {
        return this.texels;
    }

    int referenceCount() {
        return this.referenceCount;
    }

    int decalCount() {
        return this.decalCount;
    }

    void build(List<GridDecal> decals) {
        Arrays.fill(this.referencesPerCell, 0);
        this.decalCount = countCellReferences(decals);
        this.referenceCount = writeCellRanges();
        for (int decalIndex = 0; decalIndex < this.decalCount; decalIndex++) {
            GridDecal decal = decals.get(decalIndex);
            writeReferences(decal, decalIndex);
            writeDecalTexels(decal, decalIndex);
        }
    }

    private int countCellReferences(List<GridDecal> decals) {
        int totalReferences = 0;
        int accepted = 0;
        int limit = Math.min(decals.size(), LumenDecals.MAX_VISIBLE_DECALS);
        while (accepted < limit) {
            CellRange range = CellRange.of(decals.get(accepted));
            if (totalReferences + range.cellCount() > MAX_CELL_REFERENCES) {
                break;
            }
            totalReferences += range.cellCount();
            range.forEachCell(cell -> this.referencesPerCell[cell]++);
            accepted++;
        }
        return accepted;
    }

    private int writeCellRanges() {
        int start = 0;
        for (int cell = 0; cell < CELL_COUNT; cell++) {
            int count = this.referencesPerCell[cell];
            this.nextReferenceOfCell[cell] = start;
            writeTexel(cell, REFERENCE_BASE_TEXEL + start, count, 0.0f, 0.0f);
            start += count;
        }
        return start;
    }

    private void writeReferences(GridDecal decal, int decalIndex) {
        CellRange.of(decal).forEachCell(cell -> {
            int reference = this.nextReferenceOfCell[cell]++;
            writeTexel(REFERENCE_BASE_TEXEL + reference, decalIndex, 0.0f, 0.0f, 0.0f);
        });
    }

    private void writeDecalTexels(GridDecal decal, int decalIndex) {
        int first = DECAL_BASE_TEXEL + decalIndex * TEXELS_PER_DECAL;
        writeTexel(first, decal.centerX(), decal.centerY(), decal.centerZ(), 1.0f / decal.halfDepth());
        writeTexel(first + 1, decal.rightX() / decal.halfWidth(), decal.rightY() / decal.halfWidth(),
                decal.rightZ() / decal.halfWidth(), decal.opacity());
        writeTexel(first + 2, decal.upX() / decal.halfHeight(), decal.upY() / decal.halfHeight(),
                decal.upZ() / decal.halfHeight(), decal.emission());
        writeTexel(first + 3, decal.minU(), decal.minV(), decal.maxU(), decal.maxV());
        writeTexel(first + 4, decal.red(), decal.green(), decal.blue(), 0.0f);
    }

    private void writeTexel(int texel, float x, float y, float z, float w) {
        int offset = texel * FLOATS_PER_TEXEL;
        this.texels[offset] = x;
        this.texels[offset + 1] = y;
        this.texels[offset + 2] = z;
        this.texels[offset + 3] = w;
    }

    static int cellIndex(int cellX, int cellY, int cellZ) {
        return (cellY * GRID_WIDTH + cellZ) * GRID_WIDTH + cellX;
    }

    record GridDecal(float centerX, float centerY, float centerZ, float rightX, float rightY, float rightZ, float upX,
            float upY, float upZ, float normalX, float normalY, float normalZ, float halfWidth, float halfHeight,
            float halfDepth, float minU, float minV, float maxU, float maxV, float red, float green, float blue,
            float opacity, float emission) {
        float extentX() {
            return Math.abs(this.rightX) * this.halfWidth + Math.abs(this.upX) * this.halfHeight
                    + Math.abs(this.normalX) * this.halfDepth;
        }

        float extentY() {
            return Math.abs(this.rightY) * this.halfWidth + Math.abs(this.upY) * this.halfHeight
                    + Math.abs(this.normalY) * this.halfDepth;
        }

        float extentZ() {
            return Math.abs(this.rightZ) * this.halfWidth + Math.abs(this.upZ) * this.halfHeight
                    + Math.abs(this.normalZ) * this.halfDepth;
        }

        boolean overlapsGrid() {
            return CellRange.of(this).cellCount() > 0;
        }
    }

    private record CellRange(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        static CellRange of(GridDecal decal) {
            return new CellRange(firstCell(decal.centerX() - decal.extentX()),
                    firstCell(decal.centerY() - decal.extentY()),
                    firstCell(decal.centerZ() - decal.extentZ()),
                    lastCell(decal.centerX() + decal.extentX(), GRID_WIDTH),
                    lastCell(decal.centerY() + decal.extentY(), GRID_HEIGHT),
                    lastCell(decal.centerZ() + decal.extentZ(), GRID_WIDTH));
        }

        int cellCount() {
            if (this.maxX < this.minX || this.maxY < this.minY || this.maxZ < this.minZ) {
                return 0;
            }
            return (this.maxX - this.minX + 1) * (this.maxY - this.minY + 1) * (this.maxZ - this.minZ + 1);
        }

        void forEachCell(CellAction action) {
            for (int cellY = this.minY; cellY <= this.maxY; cellY++) {
                for (int cellZ = this.minZ; cellZ <= this.maxZ; cellZ++) {
                    for (int cellX = this.minX; cellX <= this.maxX; cellX++) {
                        action.accept(cellIndex(cellX, cellY, cellZ));
                    }
                }
            }
        }

        private static int firstCell(float coordinate) {
            return Math.max((int) Math.floor(coordinate / CELL_SIZE), 0);
        }

        private static int lastCell(float coordinate, int cellsOnAxis) {
            return Math.min((int) Math.floor(coordinate / CELL_SIZE), cellsOnAxis - 1);
        }
    }

    @FunctionalInterface
    private interface CellAction {
        void accept(int cell);
    }
}
