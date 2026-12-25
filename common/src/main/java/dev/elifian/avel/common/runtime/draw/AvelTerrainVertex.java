package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.lwjgl.system.MemoryUtil;

public final class AvelTerrainVertex {
    public static final int CORNER_COUNT = 4;
    public static final int EXTRA_BYTES = 20;
    public static final int ENTITY_OFFSET = 0;
    public static final int MID_TEX_OFFSET = 4;
    public static final int TANGENT_OFFSET = 8;
    public static final int NORMAL_OFFSET = 12;
    public static final int MID_BLOCK_OFFSET = 16;

    private static final int NO_BLOCK_STATE_ID = -1;
    private static final int FLUID_FLAG = 1;
    private static final int BLOCK_STATE_ID_SHIFT = 1;
    private static final int NO_BLOCK = -1;
    private static final int NO_ENTITY = packEntityAttribute(NO_BLOCK_STATE_ID, false);
    public static final long NO_STAMP = packStamp(NO_ENTITY, NO_BLOCK);

    private static final int NO_TANGENT = 0;
    private static final int NO_MID_BLOCK = 0;
    private static final float DEGENERATE_LENGTH = 1.0e-12f;
    private static final float MIN_EXACT_SQUARE_ROOT = 0x1p-40f;
    private static final float MAX_EXACT_SQUARE_ROOT = 0x1p40f;
    private static final float NEARLY_VERTICAL = 0.999f;
    private static final float RIGHT_HANDED = 1.0f;
    private static final float LEFT_HANDED = -1.0f;
    private static final float NORMAL_W = 0.0f;
    private static final float QUARTER = 0.25f;
    private static final float BLOCK_CENTRE = 0.5f;
    private static final float MID_BLOCK_UNITS_PER_BLOCK = 64.0f;
    private static final int SIGNED_BYTE_MIN = -128;
    private static final int SIGNED_BYTE_MAX = 127;
    private static final float SNORM8_SCALE = 127.0f;
    private static final float UNORM16_SCALE = 65535.0f;
    private static final int BYTE_MASK = 0xFF;
    private static final int SECTION_COORDINATE_MASK = 15;
    private static final int LIGHT_LEVEL_MASK = 15;
    private static final int X_BYTE = 0;
    private static final int Y_BYTE = 1;
    private static final int Z_BYTE = 2;
    private static final int LIGHT_EMISSION_BYTE = 3;
    private static final int EMISSION_PALETTE_INDEX_SHIFT = 4;
    private static final int EMISSION_PALETTE_INDEX_MASK = 15;

    private static final ThreadLocal<BlockContext> BLOCK_CONTEXT = ThreadLocal.withInitial(BlockContext::new);

    private final Corner[] corners = {new Corner(), new Corner(), new Corner(), new Corner()};

    private float faceNormalX;
    private float faceNormalY;
    private float faceNormalZ;
    private int packedNormal;
    private int packedTangent;
    private int packedMidTexCoord;
    private boolean axisShortcuts = true;

    public static void beginBlock(BlockState state, int blockX, int blockY, int blockZ) {
        int entity = packEntityAttribute(blockStateId(state), false);
        int block = packBlock(blockX, blockY, blockZ, state.getLightEmission(), emissionPaletteIndex(state));
        BLOCK_CONTEXT.get().stamp = packStamp(entity, block);
    }

    public static void beginFluid(BlockState state, FluidState fluid, int blockX, int blockY, int blockZ) {
        BlockState fluidBlock = fluid.createLegacyBlock();
        int entity = packEntityAttribute(AvelRuntimeManager.get().materials().fluidId(fluid), true);
        int block = packBlock(blockX, blockY, blockZ, state.getLightEmission(), emissionPaletteIndex(fluidBlock));
        BLOCK_CONTEXT.get().stamp = packStamp(entity, block);
    }

    public static void endBlock() {
        BLOCK_CONTEXT.get().stamp = NO_STAMP;
    }

    public static long currentStamp() {
        return BLOCK_CONTEXT.get().stamp;
    }

    public static long packStamp(int entityAttribute, int block) {
        return (long) block << Integer.SIZE | Integer.toUnsignedLong(entityAttribute);
    }

    public static int entityAttributeOf(long stamp) {
        return (int) stamp;
    }

    public static int blockOf(long stamp) {
        return (int) (stamp >>> Integer.SIZE);
    }

    public static int blockStateIdOf(int entityAttribute) {
        int nonZeroId = entityAttribute >>> BLOCK_STATE_ID_SHIFT;
        return nonZeroId - 1;
    }

    public static boolean isFluid(int entityAttribute) {
        return (entityAttribute & FLUID_FLAG) != 0;
    }

    public void setCorner(int corner, float x, float y, float z, float u, float v, long stamp) {
        Corner target = this.corners[corner];
        target.x = x;
        target.y = y;
        target.z = z;
        target.u = u;
        target.v = v;
        target.stamp = stamp;
    }

    /** Skips the square root and the divisions where a vector has a single non-zero component; the packed result is identical. */
    public void setAxisShortcuts(boolean axisShortcuts) {
        this.axisShortcuts = axisShortcuts;
    }

    public void deriveQuadAttributes() {
        deriveFaceNormal();
        this.packedNormal = packSnorm8(this.faceNormalX, this.faceNormalY, this.faceNormalZ, NORMAL_W);
        this.packedTangent = derivePackedTangent();
        this.packedMidTexCoord = derivePackedMidTexCoord();
    }

    public int packedNormal() {
        return this.packedNormal;
    }

    public int packedTangent() {
        return this.packedTangent;
    }

    public void writeExtraBytes(long address, int stride) {
        deriveQuadAttributes();
        for (int i = 0; i < CORNER_COUNT; i++) writeCorner(address + (long) i * stride, this.corners[i]);
    }

    private void deriveFaceNormal() {
        Corner first = this.corners[0];
        Corner second = this.corners[1];
        Corner third = this.corners[2];
        Corner fourth = this.corners[3];
        float diagonalAX = third.x - first.x;
        float diagonalAY = third.y - first.y;
        float diagonalAZ = third.z - first.z;
        float diagonalBX = fourth.x - second.x;
        float diagonalBY = fourth.y - second.y;
        float diagonalBZ = fourth.z - second.z;
        float crossX = diagonalAY * diagonalBZ - diagonalAZ * diagonalBY;
        float crossY = diagonalAZ * diagonalBX - diagonalAX * diagonalBZ;
        float crossZ = diagonalAX * diagonalBY - diagonalAY * diagonalBX;
        float length = length(crossX, crossY, crossZ);
        if (isDegenerate(length)) {
            this.faceNormalX = 0.0f;
            this.faceNormalY = 1.0f;
            this.faceNormalZ = 0.0f;
            return;
        }
        this.faceNormalX = normalized(crossX, length);
        this.faceNormalY = normalized(crossY, length);
        this.faceNormalZ = normalized(crossZ, length);
    }

    private int derivePackedTangent() {
        int tangent = packTriangleTangent(this.corners[0], this.corners[1], this.corners[2]);
        if (tangent == NO_TANGENT) tangent = packTriangleTangent(this.corners[2], this.corners[3], this.corners[0]);
        if (tangent == NO_TANGENT) tangent = packAnyTangentPerpendicularToNormal();
        return tangent;
    }

    private int packTriangleTangent(Corner origin, Corner second, Corner third) {
        float edge1X = second.x - origin.x;
        float edge1Y = second.y - origin.y;
        float edge1Z = second.z - origin.z;
        float edge2X = third.x - origin.x;
        float edge2Y = third.y - origin.y;
        float edge2Z = third.z - origin.z;
        float deltaU1 = second.u - origin.u;
        float deltaV1 = second.v - origin.v;
        float deltaU2 = third.u - origin.u;
        float deltaV2 = third.v - origin.v;
        float uvDeterminant = deltaU1 * deltaV2 - deltaU2 * deltaV1;
        if (uvDeterminant == 0.0f) return NO_TANGENT;
        float inverseDeterminant = 1.0f / uvDeterminant;
        float tangentX = inverseDeterminant * (deltaV2 * edge1X - deltaV1 * edge2X);
        float tangentY = inverseDeterminant * (deltaV2 * edge1Y - deltaV1 * edge2Y);
        float tangentZ = inverseDeterminant * (deltaV2 * edge1Z - deltaV1 * edge2Z);
        float bitangentX = inverseDeterminant * (deltaU1 * edge2X - deltaU2 * edge1X);
        float bitangentY = inverseDeterminant * (deltaU1 * edge2Y - deltaU2 * edge1Y);
        float bitangentZ = inverseDeterminant * (deltaU1 * edge2Z - deltaU2 * edge1Z);
        float alongNormal = dot(tangentX, tangentY, tangentZ, this.faceNormalX, this.faceNormalY, this.faceNormalZ);
        tangentX -= this.faceNormalX * alongNormal;
        tangentY -= this.faceNormalY * alongNormal;
        tangentZ -= this.faceNormalZ * alongNormal;
        float length = length(tangentX, tangentY, tangentZ);
        if (isDegenerate(length)) return NO_TANGENT;
        tangentX = normalized(tangentX, length);
        tangentY = normalized(tangentY, length);
        tangentZ = normalized(tangentZ, length);
        float handedness = handedness(tangentX, tangentY, tangentZ, bitangentX, bitangentY, bitangentZ);
        return packSnorm8(tangentX, tangentY, tangentZ, handedness);
    }

    private float handedness(float tangentX, float tangentY, float tangentZ, float bitangentX, float bitangentY, float bitangentZ) {
        float crossX = tangentY * this.faceNormalZ - tangentZ * this.faceNormalY;
        float crossY = tangentZ * this.faceNormalX - tangentX * this.faceNormalZ;
        float crossZ = tangentX * this.faceNormalY - tangentY * this.faceNormalX;
        boolean bitangentOpposesCross = dot(bitangentX, bitangentY, bitangentZ, crossX, crossY, crossZ) < 0.0f;
        return bitangentOpposesCross ? LEFT_HANDED : RIGHT_HANDED;
    }

    private int packAnyTangentPerpendicularToNormal() {
        if (Math.abs(this.faceNormalY) < NEARLY_VERTICAL) {
            float horizontalLength = length(this.faceNormalZ, 0.0f, -this.faceNormalX);
            return packSnorm8(this.faceNormalZ / horizontalLength, 0.0f, -this.faceNormalX / horizontalLength, RIGHT_HANDED);
        }
        return packSnorm8(1.0f, 0.0f, 0.0f, RIGHT_HANDED);
    }

    private int derivePackedMidTexCoord() {
        float midU = (this.corners[0].u + this.corners[1].u + this.corners[2].u + this.corners[3].u) * QUARTER;
        float midV = (this.corners[0].v + this.corners[1].v + this.corners[2].v + this.corners[3].v) * QUARTER;
        return packUnorm16Pair(midU, midV);
    }

    private void writeCorner(long cornerAddress, Corner corner) {
        MemoryUtil.memPutInt(cornerAddress + ENTITY_OFFSET, entityAttributeOf(corner.stamp));
        MemoryUtil.memPutInt(cornerAddress + MID_TEX_OFFSET, this.packedMidTexCoord);
        MemoryUtil.memPutInt(cornerAddress + TANGENT_OFFSET, this.packedTangent);
        MemoryUtil.memPutInt(cornerAddress + NORMAL_OFFSET, this.packedNormal);
        MemoryUtil.memPutInt(cornerAddress + MID_BLOCK_OFFSET, packMidBlock(blockOf(corner.stamp), corner));
    }

    private static int packMidBlock(int block, Corner corner) {
        if (block == NO_BLOCK) return NO_MID_BLOCK;
        int offsetX = packMidBlockOffset(byteOf(block, X_BYTE) + BLOCK_CENTRE - corner.x);
        int offsetY = packMidBlockOffset(byteOf(block, Y_BYTE) + BLOCK_CENTRE - corner.y);
        int offsetZ = packMidBlockOffset(byteOf(block, Z_BYTE) + BLOCK_CENTRE - corner.z);
        return packBytes(offsetX, offsetY, offsetZ, byteOf(block, LIGHT_EMISSION_BYTE));
    }

    private static int packMidBlockOffset(float blocks) {
        int units = Math.round(blocks * MID_BLOCK_UNITS_PER_BLOCK);
        return Mth.clamp(units, SIGNED_BYTE_MIN, SIGNED_BYTE_MAX) & BYTE_MASK;
    }

    private static int blockStateId(BlockState state) {
        return AvelRuntimeManager.get().materials().blockStateId(state);
    }

    private static int emissionPaletteIndex(BlockState state) {
        return AvelRuntimeManager.get().materials().blockEmissionIndex(state.getBlock());
    }

    private static int packEntityAttribute(int blockStateId, boolean isFluid) {
        int nonZeroId = blockStateId + 1;
        int fluidFlag = isFluid ? FLUID_FLAG : 0;
        return nonZeroId << BLOCK_STATE_ID_SHIFT | fluidFlag;
    }

    private static int packBlock(int blockX, int blockY, int blockZ, int lightEmission, int emissionPaletteIndex) {
        return packBytes(blockX & SECTION_COORDINATE_MASK, blockY & SECTION_COORDINATE_MASK, blockZ & SECTION_COORDINATE_MASK, packLightAndEmission(lightEmission, emissionPaletteIndex));
    }

    private static int packLightAndEmission(int lightEmission, int emissionPaletteIndex) {
        int paletteBits = (emissionPaletteIndex & EMISSION_PALETTE_INDEX_MASK) << EMISSION_PALETTE_INDEX_SHIFT;
        return paletteBits | lightEmission & LIGHT_LEVEL_MASK;
    }

    private float length(float x, float y, float z) {
        if (this.axisShortcuts) {
            if (y == 0.0f && z == 0.0f && isSquareRootExact(x)) return Math.abs(x);
            if (x == 0.0f && z == 0.0f && isSquareRootExact(y)) return Math.abs(y);
            if (x == 0.0f && y == 0.0f && isSquareRootExact(z)) return Math.abs(z);
        }
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private float normalized(float component, float length) {
        return this.axisShortcuts && component == 0.0f ? component : component / length;
    }

    /** For a float that cannot overflow or underflow when squared, sqrt(x * x) rounds back to |x|, so the root of a single-axis vector is its component. */
    private static boolean isSquareRootExact(float component) {
        float magnitude = Math.abs(component);
        return magnitude >= MIN_EXACT_SQUARE_ROOT && magnitude <= MAX_EXACT_SQUARE_ROOT;
    }

    private static float dot(float ax, float ay, float az, float bx, float by, float bz) {
        return ax * bx + ay * by + az * bz;
    }

    private static boolean isDegenerate(float length) {
        return !(length > DEGENERATE_LENGTH);
    }

    private static int packSnorm8(float x, float y, float z, float w) {
        return packBytes(snorm8(x), snorm8(y), snorm8(z), snorm8(w));
    }

    private static int snorm8(float value) {
        float clamped = Mth.clamp(value, -1.0f, 1.0f);
        return Math.round(clamped * SNORM8_SCALE) & BYTE_MASK;
    }

    private static int packUnorm16Pair(float low, float high) {
        return unorm16(low) | unorm16(high) << Short.SIZE;
    }

    private static int unorm16(float value) {
        float clamped = Mth.clamp(value, 0.0f, 1.0f);
        return Math.round(clamped * UNORM16_SCALE);
    }

    private static int packBytes(int first, int second, int third, int fourth) {
        return first | second << Byte.SIZE | third << 2 * Byte.SIZE | fourth << 3 * Byte.SIZE;
    }

    private static int byteOf(int packed, int byteIndex) {
        return packed >>> byteIndex * Byte.SIZE & BYTE_MASK;
    }

    private static final class BlockContext {
        private long stamp = NO_STAMP;
    }

    private static final class Corner {
        private float x;
        private float y;
        private float z;
        private float u;
        private float v;
        private long stamp;
    }
}
