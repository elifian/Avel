package dev.elifian.avel.common.runtime.draw;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import java.nio.ByteBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.lwjgl.system.MemoryUtil;
//#if MC >= 26.3
//$$ import com.google.common.math.IntMath;
//$$ import com.mojang.blaze3d.vertex.QuadInstance;
//$$ import com.mojang.renderpearl.api.GpuFormat;
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import dev.elifian.avel.common.mixin.access.RenderPipelineAccessor;
//$$ import java.util.ArrayList;
//$$ import java.util.Collections;
//$$ import java.util.List;
//$$ import net.minecraft.client.renderer.RenderPipelines;
//$$ import net.minecraft.client.renderer.oit.OitPipelineSet;
//$$ import net.minecraft.util.ARGB;
//#else
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.block.model.BakedQuad;
//#if MC < 1.21.1
//$$ import com.google.common.collect.ImmutableList;
//$$ import com.google.common.collect.ImmutableMap;
//#endif
//#endif

public final class AvelVanillaBlockVertex {
    public static final int BLOCK_VERTEX_BYTES = 32;
    public static final int EXTRA_BYTES = 16;
    public static final int EXTENDED_VERTEX_BYTES = BLOCK_VERTEX_BYTES + EXTRA_BYTES;

    private static final int POSITION_X = 0;
    private static final int POSITION_Y = 4;
    private static final int POSITION_Z = 8;
    private static final int TEXTURE_U = 16;
    private static final int TEXTURE_V = 20;
    private static final int NORMAL_AND_PADDING = 28;
    private static final int ENTITY = BLOCK_VERTEX_BYTES;
    private static final int MID_TEX = BLOCK_VERTEX_BYTES + 4;
    private static final int TANGENT = BLOCK_VERTEX_BYTES + 8;
    private static final int MID_BLOCK = BLOCK_VERTEX_BYTES + 12;
    private static final int FLUID_KIND = 1;
    private static final int BLOCK_KIND = -1;
    private static final int UNSIGNED_SHORT_MASK = 0xFFFF;
    private static final int UNSIGNED_BYTE_MASK = 0xFF;
    private static final int MAX_UNSIGNED_BYTE = 255;
    private static final float ROUNDING_BIAS = 0.5f;
//#if MC >= 26.3
    //$$ private static final int NORMAL_SEMANTIC_BIT = 1 << 6;
    //$$ private static boolean usesExtendedTerrainFormat;
//#else
    private static final int BLOCK_VERTEX_INTS = BLOCK_VERTEX_BYTES / Integer.BYTES;
    private static final int COLOR_ALPHA = 15;
    private static final int UV_INDEX_UNUSED_BY_VANILLA = 3;
//#endif

    private static final ThreadLocal<Mesher> MESHER = ThreadLocal.withInitial(Mesher::new);

    private static volatile VertexFormat createdExtendedFormat;

    private AvelVanillaBlockVertex() {
    }

    public static VertexFormat terrainFormat(VertexFormat vanillaFormat) {
        return AvelWorld.isInstalled() ? extendedFormat(vanillaFormat) : vanillaFormat;
    }

    public static VertexFormat extendedFormat(VertexFormat format) {
        return format == DefaultVertexFormat.BLOCK ? ExtendedFormat.FORMAT : format;
    }

    public static boolean isExtended(VertexFormat format) {
        return format != null && format == createdExtendedFormat;
    }

    public static void beginFluidContext(BlockState state, FluidState fluid, BlockPos pos) {
        if (AvelWorld.isInstalled()) AvelTerrainVertex.beginFluid(state, fluid, pos.getX(), pos.getY(), pos.getZ());
    }

    public static void beginBlockContext(BlockState state, BlockPos pos) {
        if (AvelWorld.isInstalled()) AvelTerrainVertex.beginBlock(state, pos.getX(), pos.getY(), pos.getZ());
    }

    public static void stampBlockContext(long vertexAddress) {
        long stamp = AvelTerrainVertex.currentStamp();
        MemoryUtil.memPutInt(vertexAddress + ENTITY, AvelTerrainVertex.entityAttributeOf(stamp));
        MemoryUtil.memPutInt(vertexAddress + MID_BLOCK, AvelTerrainVertex.blockOf(stamp));
    }

    public static boolean completesQuad(int vertexCount) {
        return vertexCount != 0 && vertexCount % AvelTerrainVertex.CORNER_COUNT == 0;
    }

    public static boolean isLastCornerOfQuad(int vertexIndex) {
        return vertexIndex % AvelTerrainVertex.CORNER_COUNT == AvelTerrainVertex.CORNER_COUNT - 1;
    }

    public static void writeQuadAttributesEndingAt(long lastVertexAddress, int stride) {
        long firstVertexAddress = lastVertexAddress - (long) (AvelTerrainVertex.CORNER_COUNT - 1) * stride;
        Mesher mesher = MESHER.get();
        for (int corner = 0; corner < AvelTerrainVertex.CORNER_COUNT; corner++) {
            readCorner(mesher.quad, corner, firstVertexAddress + (long) corner * stride);
        }
        mesher.quad.setAxisShortcuts(AvelRuntimeManager.get().setting(AvelConfig.TERRAIN_AXIS_SHORTCUTS));
        mesher.quad.writeExtraBytes(mesher.scratchAddress, AvelTerrainVertex.EXTRA_BYTES);
        for (int corner = 0; corner < AvelTerrainVertex.CORNER_COUNT; corner++) {
            long extraBytes = mesher.scratchAddress + (long) corner * AvelTerrainVertex.EXTRA_BYTES;
            copyQuadAttributes(extraBytes, firstVertexAddress + (long) corner * stride);
        }
    }

    private static void readCorner(AvelTerrainVertex quad, int corner, long vertexAddress) {
        long stamp = AvelTerrainVertex.packStamp(MemoryUtil.memGetInt(vertexAddress + ENTITY), MemoryUtil.memGetInt(vertexAddress + MID_BLOCK));
        quad.setCorner(corner, MemoryUtil.memGetFloat(vertexAddress + POSITION_X), MemoryUtil.memGetFloat(vertexAddress + POSITION_Y), MemoryUtil.memGetFloat(vertexAddress + POSITION_Z), MemoryUtil.memGetFloat(vertexAddress + TEXTURE_U), MemoryUtil.memGetFloat(vertexAddress + TEXTURE_V), stamp);
    }

    private static void copyQuadAttributes(long extraBytes, long vertexAddress) {
        int entityAttribute = MemoryUtil.memGetInt(extraBytes + AvelTerrainVertex.ENTITY_OFFSET);
        MemoryUtil.memPutInt(vertexAddress + ENTITY, toVanillaEntityAttribute(entityAttribute));
        copyInt(extraBytes + AvelTerrainVertex.MID_TEX_OFFSET, vertexAddress + MID_TEX);
        copyInt(extraBytes + AvelTerrainVertex.TANGENT_OFFSET, vertexAddress + TANGENT);
        copyInt(extraBytes + AvelTerrainVertex.NORMAL_OFFSET, vertexAddress + NORMAL_AND_PADDING);
        copyInt(extraBytes + AvelTerrainVertex.MID_BLOCK_OFFSET, vertexAddress + MID_BLOCK);
    }

    private static int toVanillaEntityAttribute(int entityAttribute) {
        int blockStateId = AvelTerrainVertex.blockStateIdOf(entityAttribute);
        int kind = AvelTerrainVertex.isFluid(entityAttribute) ? FLUID_KIND : BLOCK_KIND;
        return packShortPair(blockStateId, kind);
    }

    private static int packShortPair(int low, int high) {
        return low & UNSIGNED_SHORT_MASK | high << Short.SIZE;
    }

    private static void copyInt(long source, long destination) {
        MemoryUtil.memPutInt(destination, MemoryUtil.memGetInt(source));
    }

    private static final class Mesher {
        private final AvelTerrainVertex quad = new AvelTerrainVertex();
        private final ByteBuffer scratch = ByteBuffer.allocateDirect(AvelTerrainVertex.CORNER_COUNT * AvelTerrainVertex.EXTRA_BYTES);
        private final long scratchAddress = MemoryUtil.memAddress(this.scratch);
    }

    private static final class ExtendedFormat {
//#if MC >= 26.3
        //$$ private static final VertexFormat FORMAT = VertexFormat.builder(0)
                //$$ .addAttribute("Position", GpuFormat.RGB32_FLOAT)
                //$$ .addAttribute("Color", GpuFormat.RGBA8_UNORM)
                //$$ .addAttribute("UV0", GpuFormat.RG32_FLOAT)
                //$$ .addAttribute("UV2", GpuFormat.RG16_SINT)
                //$$ .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
                //$$ .addAttribute(AvelVertexLayouts.ATTR_ENTITY, GpuFormat.RG16_SINT)
                //$$ .addAttribute(AvelVertexLayouts.ATTR_MID_TEX, GpuFormat.RG16_UNORM)
                //$$ .addAttribute(AvelVertexLayouts.ATTR_TANGENT, GpuFormat.RGBA8_SNORM)
                //$$ .addAttribute(AvelVertexLayouts.ATTR_MID_BLOCK, GpuFormat.RGBA8_SNORM)
                //$$ .build();
//#elseif MC >= 1.21.1
        private static final VertexFormatElement ENTITY_ELEMENT = registerHighestFreeIdBelow(VertexFormatElement.MAX_COUNT, UV_INDEX_UNUSED_BY_VANILLA, VertexFormatElement.Type.SHORT, VertexFormatElement.Usage.UV, 2);
        private static final VertexFormatElement MID_TEX_ELEMENT = registerHighestFreeIdBelow(ENTITY_ELEMENT.id(), 0, VertexFormatElement.Type.USHORT, VertexFormatElement.Usage.NORMAL, 2);
        private static final VertexFormatElement TANGENT_ELEMENT = registerHighestFreeIdBelow(MID_TEX_ELEMENT.id(), 0, VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.NORMAL, 4);
        private static final VertexFormatElement MID_BLOCK_ELEMENT = registerHighestFreeIdBelow(TANGENT_ELEMENT.id(), 0, VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.POSITION, 4);
        private static final int EXTRA_ELEMENTS_MASK = ENTITY_ELEMENT.mask() | MID_TEX_ELEMENT.mask() | TANGENT_ELEMENT.mask() | MID_BLOCK_ELEMENT.mask();
        private static final VertexFormat FORMAT = VertexFormat.builder()
                .add("Position", VertexFormatElement.POSITION)
                .add("Color", VertexFormatElement.COLOR)
                .add("UV0", VertexFormatElement.UV0)
                .add("UV2", VertexFormatElement.UV2)
                .add("Normal", VertexFormatElement.NORMAL)
                .padding(1)
                .add(AvelVertexLayouts.ATTR_ENTITY, ENTITY_ELEMENT)
                .add(AvelVertexLayouts.ATTR_MID_TEX, MID_TEX_ELEMENT)
                .add(AvelVertexLayouts.ATTR_TANGENT, TANGENT_ELEMENT)
                .add(AvelVertexLayouts.ATTR_MID_BLOCK, MID_BLOCK_ELEMENT)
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

//#if MC >= 1.21.1 && MC < 26.3
        private static VertexFormatElement registerHighestFreeIdBelow(int previousId, int index, VertexFormatElement.Type type, VertexFormatElement.Usage usage, int count) {
            for (int id = previousId - 1; id >= 0; id--) {
                if (VertexFormatElement.byId(id) == null) {
                    return VertexFormatElement.register(id, index, type, usage, count);
                }
            }
            throw new IllegalStateException("No free vertex format element id for the extended block format");
        }
//#elseif MC < 1.21.1
        //$$ private static VertexFormat createExtendedFormat() {
            //$$ ImmutableMap.Builder<String, VertexFormatElement> elements = ImmutableMap.builder();
            //$$ ImmutableList<String> blockNames = DefaultVertexFormat.BLOCK.getElementAttributeNames();
            //$$ ImmutableList<VertexFormatElement> blockElements = DefaultVertexFormat.BLOCK.getElements();
            //$$ for (int i = 0; i < blockElements.size(); i++) elements.put(blockNames.get(i), blockElements.get(i));
            //$$ elements.put(AvelVertexLayouts.ATTR_ENTITY, new VertexFormatElement(UV_INDEX_UNUSED_BY_VANILLA, VertexFormatElement.Type.SHORT, VertexFormatElement.Usage.UV, 2));
            //$$ elements.put(AvelVertexLayouts.ATTR_MID_TEX, new VertexFormatElement(0, VertexFormatElement.Type.USHORT, VertexFormatElement.Usage.NORMAL, 2));
            //$$ elements.put(AvelVertexLayouts.ATTR_TANGENT, new VertexFormatElement(0, VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.NORMAL, 4));
            //$$ elements.put(AvelVertexLayouts.ATTR_MID_BLOCK, new VertexFormatElement(0, VertexFormatElement.Type.BYTE, VertexFormatElement.Usage.GENERIC, 4));
            //$$ return new VertexFormat(elements.build());
        //$$ }
//#endif
    }

//#if MC >= 26.3
    //$$ public static int extraElementsMask() {
        //$$ return NORMAL_SEMANTIC_BIT;
    //$$ }
//$$
    //$$ public static boolean useExtendedTerrainFormat(boolean isExtended) {
        //$$ if (isExtended == usesExtendedTerrainFormat) return false;
        //$$ usesExtendedTerrainFormat = isExtended;
        //$$ terrainPipelines().forEach(pipeline -> bindTerrainFormat(pipeline, isExtended));
        //$$ return true;
    //$$ }
//$$
    //$$ public static int terrainVertexAlignment() {
        //$$ int vanillaBytes = DefaultVertexFormat.BLOCK.getVertexSize();
        //$$ return vanillaBytes / IntMath.gcd(vanillaBytes, EXTENDED_VERTEX_BYTES) * EXTENDED_VERTEX_BYTES;
    //$$ }
//$$
    //$$ public static void moveBrightnessIntoAlpha(QuadInstance instance) {
        //$$ for (int corner = 0; corner < AvelTerrainVertex.CORNER_COUNT; corner++) {
            //$$ int brightness = instance.getColor(corner) & UNSIGNED_BYTE_MASK;
            //$$ instance.setColor(corner, ARGB.color(brightness, MAX_UNSIGNED_BYTE, MAX_UNSIGNED_BYTE, MAX_UNSIGNED_BYTE));
        //$$ }
    //$$ }
//$$
    //$$ private static List<RenderPipeline> terrainPipelines() {
        //$$ List<RenderPipeline> pipelines = new ArrayList<>(List.of(RenderPipelines.SOLID_TERRAIN, RenderPipelines.SOLID_TERRAIN_MULTIDRAW, RenderPipelines.CUTOUT_TERRAIN, RenderPipelines.CUTOUT_TERRAIN_MULTIDRAW, RenderPipelines.TRANSLUCENT_TERRAIN, RenderPipelines.TRANSLUCENT_TERRAIN_MULTIDRAW, RenderPipelines.WIREFRAME, RenderPipelines.WIREFRAME_MULTIDRAW));
        //$$ for (OitPipelineSet set : List.of(RenderPipelines.OIT_TERRAIN, RenderPipelines.OIT_TERRAIN_MULTIDRAW)) {
            //$$ pipelines.add(set.depthBoundsPipeline());
            //$$ pipelines.add(set.transmittancePipeline());
            //$$ pipelines.add(set.accumulatePipeline());
        //$$ }
        //$$ return pipelines;
    //$$ }
//$$
    //$$ private static void bindTerrainFormat(RenderPipeline pipeline, boolean isExtended) {
        //$$ List<VertexFormat> bindings = new ArrayList<>(pipeline.getVertexFormatBindings());
        //$$ bindings.set(0, isExtended ? ExtendedFormat.FORMAT : DefaultVertexFormat.BLOCK);
        //$$ ((RenderPipelineAccessor) pipeline).avel$setVertexFormats(Collections.unmodifiableList(bindings));
    //$$ }
//#elseif MC >= 1.21.1
    public static int extraElementsMask() {
        return ExtendedFormat.EXTRA_ELEMENTS_MASK;
    }
//#else
    //$$ public static int firstExtraElementIndex() {
        //$$ return DefaultVertexFormat.BLOCK.getElements().size();
    //$$ }
//#endif

//#if MC < 26.3
    public static boolean shouldMoveBrightnessIntoAlpha(BakedQuad quad, float[] brightness) {
        return brightness.length == AvelTerrainVertex.CORNER_COUNT && quad.getVertices().length == AvelTerrainVertex.CORNER_COUNT * BLOCK_VERTEX_INTS && AvelWorld.hasSeparateAo();
    }

    public static void moveBrightnessIntoAlpha(long lastVertexAddress, int stride, float[] brightness) {
        long firstVertexAddress = lastVertexAddress - (long) (brightness.length - 1) * stride;
        for (int i = 0; i < brightness.length; i++) {
            scaleAlpha(firstVertexAddress + (long) i * stride + COLOR_ALPHA, brightness[i]);
        }
    }

    private static void scaleAlpha(long alphaAddress, float brightness) {
        int alpha = MemoryUtil.memGetByte(alphaAddress) & UNSIGNED_BYTE_MASK;
        int scaledAlpha = (int) (alpha * brightness + ROUNDING_BIAS);
        MemoryUtil.memPutByte(alphaAddress, (byte) Math.min(MAX_UNSIGNED_BYTE, scaledAlpha));
    }
//#endif
}
