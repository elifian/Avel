//#file-if MC >= 1.21.1
package dev.elifian.avel.common.compat.sodium.vertex;

//#if MC >= 26.3
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import com.mojang.renderpearl.api.GpuFormat;
//$$ import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
//$$ import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
//$$ import dev.elifian.avel.common.runtime.host.AvelWorld;
//$$ import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
//$$ import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
//$$ import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
//#else
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.COLOR_OFFSET;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.LIGHT_OFFSET;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.POSITION_OFFSET;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.STRIDE;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TERRAIN_ATTRIBUTES;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TEXTURE_OFFSET;

import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TerrainAttribute;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.caffeinemc.mods.sodium.client.gl.attribute.GlVertexAttributeFormat;
import net.caffeinemc.mods.sodium.client.gl.attribute.GlVertexFormat;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderBindingPoints;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.DefaultChunkMeshAttributes;
import net.caffeinemc.mods.sodium.client.render.vertex.VertexFormatAttribute;
//#endif

public final class AvelSodiumChunkVertex implements ChunkVertexType {
    public static final AvelSodiumChunkVertex INSTANCE = new AvelSodiumChunkVertex();

//#if MC >= 26.3
    //$$ private static final VertexFormat VERTEX_FORMAT = VertexFormat.builder(0)
            //$$ .addAttribute("a_Position", GpuFormat.RG32_UINT)
            //$$ .addAttribute("a_Color", GpuFormat.RGBA8_UNORM)
            //$$ .addAttribute("a_TexCoord", GpuFormat.RG16_UINT)
            //$$ .addAttribute("a_LightAndData", GpuFormat.RGBA8_UINT)
            //$$ .addAttribute(AvelVertexLayouts.ATTR_ENTITY, GpuFormat.R32_UINT)
            //$$ .addAttribute(AvelVertexLayouts.ATTR_MID_TEX, GpuFormat.RG16_UNORM)
            //$$ .addAttribute(AvelVertexLayouts.ATTR_TANGENT, GpuFormat.RGBA8_SNORM)
            //$$ .addAttribute(AvelVertexLayouts.ATTR_NORMAL, GpuFormat.RGBA8_SNORM)
            //$$ .addAttribute(AvelVertexLayouts.ATTR_MID_BLOCK, GpuFormat.RGBA8_SNORM)
            //$$ .build();
//#else
    private static final int FIRST_TERRAIN_ATTRIBUTE_LOCATION = ChunkShaderBindingPoints.ATTRIBUTE_LIGHT_MATERIAL_INDEX + 1;
    private static final GlVertexFormat VERTEX_FORMAT = createVertexFormat();
//#endif

    private AvelSodiumChunkVertex() {
    }

    public static ChunkVertexType chooseForNewSectionManager() {
        boolean isPackInstalled = AvelWorld.isInstalled();
        AvelSodiumCompat.setUsesExtendedVertexFormat(isPackInstalled);
        return isPackInstalled ? INSTANCE : ChunkMeshFormats.COMPACT;
    }

    public static ChunkVertexType currentVertexType() {
        return AvelSodiumCompat.usesExtendedVertexFormat() ? INSTANCE : ChunkMeshFormats.COMPACT;
    }

    @Override
//#if MC >= 26.3
    //$$ public VertexFormat getVertexFormat() {
//#else
    public GlVertexFormat getVertexFormat() {
//#endif
        return VERTEX_FORMAT;
    }

    @Override
    public ChunkVertexEncoder getEncoder() {
        return new AvelSodiumChunkVertexEncoder();
    }

//#if MC < 26.3
    private static GlVertexFormat createVertexFormat() {
        GlVertexFormat.Builder builder = GlVertexFormat.builder(STRIDE)
                .addElement(DefaultChunkMeshAttributes.POSITION, ChunkShaderBindingPoints.ATTRIBUTE_POSITION, POSITION_OFFSET)
                .addElement(DefaultChunkMeshAttributes.COLOR, ChunkShaderBindingPoints.ATTRIBUTE_COLOR, COLOR_OFFSET)
                .addElement(DefaultChunkMeshAttributes.TEXTURE, ChunkShaderBindingPoints.ATTRIBUTE_TEXTURE, TEXTURE_OFFSET)
                .addElement(DefaultChunkMeshAttributes.LIGHT_MATERIAL_INDEX, ChunkShaderBindingPoints.ATTRIBUTE_LIGHT_MATERIAL_INDEX, LIGHT_OFFSET);
        for (int index = 0; index < TERRAIN_ATTRIBUTES.size(); index++) {
            TerrainAttribute attribute = TERRAIN_ATTRIBUTES.get(index);
            builder.addElement(toSodiumAttribute(attribute), FIRST_TERRAIN_ATTRIBUTE_LOCATION + index, attribute.offsetInVertex());
        }
        return builder.build();
    }

    private static VertexFormatAttribute toSodiumAttribute(TerrainAttribute attribute) {
        GlVertexAttributeFormat componentFormat = new GlVertexAttributeFormat(attribute.componentType().glType(), attribute.componentType().sizeBytes());
        return new VertexFormatAttribute(attribute.name(), componentFormat, attribute.componentCount(), attribute.interpretation().isNormalized(), attribute.interpretation().isInteger());
    }
//#endif
}
