package dev.elifian.chaoslumen.common.world.terrain;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.lwjgl.system.MemoryUtil;
//#if MC < 1.21.1
//$$ import com.google.common.collect.ImmutableList;
//$$ import com.google.common.collect.ImmutableMap;
//#endif

public final class LumenVanillaBlockVertex {
    public static final int BLOCK_VERTEX_BYTES = 32;
    public static final int EXTRA_BYTES = 16;
    public static final int EXTENDED_VERTEX_BYTES = BLOCK_VERTEX_BYTES + EXTRA_BYTES;
    private static final int BLOCK_VERTEX_INTS = BLOCK_VERTEX_BYTES / Integer.BYTES;

    private static final int POSITION_X = 0;
    private static final int POSITION_Y = 4;
    private static final int POSITION_Z = 8;
    private static final int COLOR_ALPHA = 15;
    private static final int TEXTURE_U = 16;
    private static final int TEXTURE_V = 20;
    private static final int NORMAL_AND_PADDING = 28;
    private static final int ENTITY = BLOCK_VERTEX_BYTES;
    private static final int MID_TEX = BLOCK_VERTEX_BYTES + 4;
    private static final int TANGENT = BLOCK_VERTEX_BYTES + 8;
    private static final int MID_BLOCK = BLOCK_VERTEX_BYTES + 12;
    private static final int UV_INDEX_UNUSED_BY_VANILLA = 3;
    private static final int FLUID_KIND = 1;
    private static final int BLOCK_KIND = -1;
    private static final int UNSIGNED_SHORT_MASK = 0xFFFF;
    private static final int UNSIGNED_BYTE_MASK = 0xFF;
    private static final int MAX_UNSIGNED_BYTE = 255;
    private static final float ROUNDING_BIAS = 0.5f;

    private static final ThreadLocal<Mesher> MESHER = ThreadLocal.withInitial(Mesher::new);

    private static volatile VertexFormat createdExtendedFormat;

    private LumenVanillaBlockVertex() {
    }

    public static VertexFormat terrainFormat(VertexFormat vanillaFormat) {
        return LumenWorld.isInstalled() ? extendedFormat(vanillaFormat) : vanillaFormat;
    }

    public static VertexFormat extendedFormat(VertexFormat format) {
        return format == DefaultVertexFormat.BLOCK ? ExtendedFormat.FORMAT : format;
    }

    public static boolean isExtended(VertexFormat format) {
        return format != null && format == createdExtendedFormat;
    }

//#if MC >= 1.21.1
    public static int extraElementsMask() {
        return ExtendedFormat.EXTRA_ELEMENTS_MASK;
    }
//#else
    //$$ public static int firstExtraElementIndex() {
        //$$ return DefaultVertexFormat.BLOCK.getElements().size();
    //$$ }
//#endif

    public static void beginFluidContext(BlockState state, FluidState fluid, BlockPos pos) {
        if (LumenWorld.isInstalled()) {
            LumenTerrainVertex.beginFluid(state, fluid, pos.getX(), pos.getY(), pos.getZ());
        }
    }

    public static void recordBlockState(BlockState state) {
        if (!LumenWorld.isInstalled()) {
            return;
        }
        Mesher mesher = MESHER.get();
        BlockPos pendingPos = mesher.pendingPos;
        if (pendingPos == null) {
            mesher.pendingState = state;
            return;
        }
        mesher.pendingPos = null;
        beginBlockContext(state, pendingPos);
    }

    public static void recordBlockPos(BlockPos pos) {
        if (!LumenWorld.isInstalled()) {
            return;
        }
        Mesher mesher = MESHER.get();
        BlockState pendingState = mesher.pendingState;
        if (pendingState == null) {
            mesher.pendingPos = pos;
            return;
        }
        mesher.pendingState = null;
        beginBlockContext(pendingState, pos);
    }

    public static void stampBlockContext(long vertexAddress) {
        long stamp = LumenTerrainVertex.currentStamp();
        MemoryUtil.memPutInt(vertexAddress + ENTITY, LumenTerrainVertex.entityAttributeOf(stamp));
        MemoryUtil.memPutInt(vertexAddress + MID_BLOCK, LumenTerrainVertex.blockOf(stamp));
    }

    public static boolean completesQuad(int vertexCount) {
        return vertexCount != 0 && vertexCount % LumenTerrainVertex.CORNER_COUNT == 0;
    }

    public static boolean isLastCornerOfQuad(int vertexIndex) {
        return vertexIndex % LumenTerrainVertex.CORNER_COUNT == LumenTerrainVertex.CORNER_COUNT - 1;
    }

    public static void writeQuadAttributesEndingAt(long lastVertexAddress, int stride) {
        long firstVertexAddress = lastVertexAddress - (long) (LumenTerrainVertex.CORNER_COUNT - 1) * stride;
        Mesher mesher = MESHER.get();
        for (int corner = 0; corner < LumenTerrainVertex.CORNER_COUNT; corner++) {
            readCorner(mesher.quad, corner, firstVertexAddress + (long) corner * stride);
        }
        mesher.quad.writeExtraBytes(mesher.scratchAddress, LumenTerrainVertex.EXTRA_BYTES);
        for (int corner = 0; corner < LumenTerrainVertex.CORNER_COUNT; corner++) {
            long extraBytes = mesher.scratchAddress + (long) corner * LumenTerrainVertex.EXTRA_BYTES;
            copyQuadAttributes(extraBytes, firstVertexAddress + (long) corner * stride);
        }
    }

    public static boolean shouldMoveBrightnessIntoAlpha(BakedQuad quad, float[] brightness) {
        return brightness.length == LumenTerrainVertex.CORNER_COUNT
                && quad.getVertices().length == LumenTerrainVertex.CORNER_COUNT * BLOCK_VERTEX_INTS
                && LumenWorld.hasSeparateAo();
    }

    public static void moveBrightnessIntoAlpha(long lastVertexAddress, int stride, float[] brightness) {
        long firstVertexAddress = lastVertexAddress - (long) (brightness.length - 1) * stride;
        for (int i = 0; i < brightness.length; i++) {
            scaleAlpha(firstVertexAddress + (long) i * stride + COLOR_ALPHA, brightness[i]);
        }
    }

    private static void beginBlockContext(BlockState state, BlockPos pos) {
        LumenTerrainVertex.beginBlock(state, pos.getX(), pos.getY(), pos.getZ());
    }

    private static void readCorner(LumenTerrainVertex quad, int corner, long vertexAddress) {
        long stamp = LumenTerrainVertex.packStamp(MemoryUtil.memGetInt(vertexAddress + ENTITY),
                MemoryUtil.memGetInt(vertexAddress + MID_BLOCK));
        quad.setCorner(corner, MemoryUtil.memGetFloat(vertexAddress + POSITION_X),
                MemoryUtil.memGetFloat(vertexAddress + POSITION_Y), MemoryUtil.memGetFloat(vertexAddress + POSITION_Z),
                MemoryUtil.memGetFloat(vertexAddress + TEXTURE_U), MemoryUtil.memGetFloat(vertexAddress + TEXTURE_V),
                stamp);
    }

    private static void copyQuadAttributes(long extraBytes, long vertexAddress) {
        int entityAttribute = MemoryUtil.memGetInt(extraBytes + LumenTerrainVertex.ENTITY_OFFSET);
        MemoryUtil.memPutInt(vertexAddress + ENTITY, toVanillaEntityAttribute(entityAttribute));
        copyInt(extraBytes + LumenTerrainVertex.MID_TEX_OFFSET, vertexAddress + MID_TEX);
        copyInt(extraBytes + LumenTerrainVertex.TANGENT_OFFSET, vertexAddress + TANGENT);
        copyInt(extraBytes + LumenTerrainVertex.NORMAL_OFFSET, vertexAddress + NORMAL_AND_PADDING);
        copyInt(extraBytes + LumenTerrainVertex.MID_BLOCK_OFFSET, vertexAddress + MID_BLOCK);
    }

    private static int toVanillaEntityAttribute(int entityAttribute) {
        int blockStateId = LumenTerrainVertex.blockStateIdOf(entityAttribute);
        int kind = LumenTerrainVertex.isFluid(entityAttribute) ? FLUID_KIND : BLOCK_KIND;
        return packShortPair(blockStateId, kind);
    }

    private static int packShortPair(int low, int high) {
        return low & UNSIGNED_SHORT_MASK | high << Short.SIZE;
    }

    private static void copyInt(long source, long destination) {
        MemoryUtil.memPutInt(destination, MemoryUtil.memGetInt(source));
    }

    private static void scaleAlpha(long alphaAddress, float brightness) {
        int alpha = MemoryUtil.memGetByte(alphaAddress) & UNSIGNED_BYTE_MASK;
        int scaledAlpha = (int) (alpha * brightness + ROUNDING_BIAS);
        MemoryUtil.memPutByte(alphaAddress, (byte) Math.min(MAX_UNSIGNED_BYTE, scaledAlpha));
    }

    private static final class Mesher {
        private final LumenTerrainVertex quad = new LumenTerrainVertex();
        private final ByteBuffer scratch =
                ByteBuffer.allocateDirect(LumenTerrainVertex.CORNER_COUNT * LumenTerrainVertex.EXTRA_BYTES);
        private final long scratchAddress = MemoryUtil.memAddress(this.scratch);
        private BlockState pendingState;
        private BlockPos pendingPos;
    }

    private static final class ExtendedFormat {
//#if MC >= 1.21.1
        private static final VertexFormatElement ENTITY_ELEMENT = registerHighestFreeIdBelow(
                VertexFormatElement.MAX_COUNT, UV_INDEX_UNUSED_BY_VANILLA, VertexFormatElement.Type.SHORT,
                VertexFormatElement.Usage.UV, 2);
        private static final VertexFormatElement MID_TEX_ELEMENT = registerHighestFreeIdBelow(ENTITY_ELEMENT.id(), 0,
                VertexFormatElement.Type.USHORT, VertexFormatElement.Usage.NORMAL, 2);
        private static final VertexFormatElement TANGENT_ELEMENT = registerHighestFreeIdBelow(MID_TEX_ELEMENT.id(), 0,
                VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.NORMAL, 4);
        private static final VertexFormatElement MID_BLOCK_ELEMENT = registerHighestFreeIdBelow(TANGENT_ELEMENT.id(),
                0, VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.POSITION, 4);
        private static final int EXTRA_ELEMENTS_MASK = ENTITY_ELEMENT.mask() | MID_TEX_ELEMENT.mask()
                | TANGENT_ELEMENT.mask() | MID_BLOCK_ELEMENT.mask();
        private static final VertexFormat FORMAT = VertexFormat.builder()
                .add("Position", VertexFormatElement.POSITION)
                .add("Color", VertexFormatElement.COLOR)
                .add("UV0", VertexFormatElement.UV0)
                .add("UV2", VertexFormatElement.UV2)
                .add("Normal", VertexFormatElement.NORMAL)
                .padding(1)
                .add(LumenVertexLayouts.ATTR_ENTITY, ENTITY_ELEMENT)
                .add(LumenVertexLayouts.ATTR_MID_TEX, MID_TEX_ELEMENT)
                .add(LumenVertexLayouts.ATTR_TANGENT, TANGENT_ELEMENT)
                .add(LumenVertexLayouts.ATTR_MID_BLOCK, MID_BLOCK_ELEMENT)
                .build();
//#else
        //$$ private static final VertexFormat FORMAT = createExtendedFormat();
//#endif

        static {
            if (FORMAT.getVertexSize() != EXTENDED_VERTEX_BYTES) {
                throw new IllegalStateException("Unexpected extended block vertex size " + FORMAT.getVertexSize());
            }
            createdExtendedFormat = FORMAT;
        }

//#if MC >= 1.21.1
        private static VertexFormatElement registerHighestFreeIdBelow(int previousId, int index,
                VertexFormatElement.Type type, VertexFormatElement.Usage usage, int count) {
            for (int id = previousId - 1; id >= 0; id--) {
                if (VertexFormatElement.byId(id) == null) {
                    return VertexFormatElement.register(id, index, type, usage, count);
                }
            }
            throw new IllegalStateException("No free vertex format element id for the extended block format");
        }
//#else
        //$$ private static VertexFormat createExtendedFormat() {
            //$$ ImmutableMap.Builder<String, VertexFormatElement> elements = ImmutableMap.builder();
            //$$ ImmutableList<String> blockNames = DefaultVertexFormat.BLOCK.getElementAttributeNames();
            //$$ ImmutableList<VertexFormatElement> blockElements = DefaultVertexFormat.BLOCK.getElements();
            //$$ for (int i = 0; i < blockElements.size(); i++) {
                //$$ elements.put(blockNames.get(i), blockElements.get(i));
            //$$ }
            //$$ elements.put(LumenVertexLayouts.ATTR_ENTITY, new VertexFormatElement(UV_INDEX_UNUSED_BY_VANILLA,
                    //$$ VertexFormatElement.Type.SHORT, VertexFormatElement.Usage.UV, 2));
            //$$ elements.put(LumenVertexLayouts.ATTR_MID_TEX, new VertexFormatElement(0, VertexFormatElement.Type.USHORT,
                    //$$ VertexFormatElement.Usage.NORMAL, 2));
            //$$ elements.put(LumenVertexLayouts.ATTR_TANGENT, new VertexFormatElement(0, VertexFormatElement.Type.BYTE,
                    //$$ VertexFormatElement.Usage.NORMAL, 4));
            //$$ elements.put(LumenVertexLayouts.ATTR_MID_BLOCK, new VertexFormatElement(0, VertexFormatElement.Type.BYTE,
                    //$$ VertexFormatElement.Usage.GENERIC, 4));
            //$$ return new VertexFormat(elements.build());
        //$$ }
//#endif
    }
}
