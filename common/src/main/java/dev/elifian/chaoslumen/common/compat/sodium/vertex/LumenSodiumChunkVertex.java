//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.vertex;

import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.COLOR_OFFSET;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.LIGHT_OFFSET;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.POSITION_OFFSET;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.STRIDE;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.TERRAIN_ATTRIBUTES;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.TEXTURE_OFFSET;

import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumCompat;
import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.TerrainAttribute;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.caffeinemc.mods.sodium.client.gl.attribute.GlVertexAttributeFormat;
import net.caffeinemc.mods.sodium.client.gl.attribute.GlVertexFormat;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderBindingPoints;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.DefaultChunkMeshAttributes;
import net.caffeinemc.mods.sodium.client.render.vertex.VertexFormatAttribute;

public final class LumenSodiumChunkVertex implements ChunkVertexType {
    public static final LumenSodiumChunkVertex INSTANCE = new LumenSodiumChunkVertex();

    private static final int FIRST_TERRAIN_ATTRIBUTE_LOCATION =
            ChunkShaderBindingPoints.ATTRIBUTE_LIGHT_MATERIAL_INDEX + 1;
    private static final GlVertexFormat VERTEX_FORMAT = createVertexFormat();

    private LumenSodiumChunkVertex() {
    }

    public static ChunkVertexType chooseForNewSectionManager() {
        boolean isPackInstalled = LumenWorld.isInstalled();
        LumenSodiumCompat.setUsesExtendedVertexFormat(isPackInstalled);
        return isPackInstalled ? INSTANCE : ChunkMeshFormats.COMPACT;
    }

    public static ChunkVertexType currentVertexType() {
        return LumenSodiumCompat.usesExtendedVertexFormat() ? INSTANCE : ChunkMeshFormats.COMPACT;
    }

    @Override
    public GlVertexFormat getVertexFormat() {
        return VERTEX_FORMAT;
    }

    @Override
    public ChunkVertexEncoder getEncoder() {
        return new LumenSodiumChunkVertexEncoder();
    }

    private static GlVertexFormat createVertexFormat() {
        GlVertexFormat.Builder builder = GlVertexFormat.builder(STRIDE)
                .addElement(DefaultChunkMeshAttributes.POSITION, ChunkShaderBindingPoints.ATTRIBUTE_POSITION,
                        POSITION_OFFSET)
                .addElement(DefaultChunkMeshAttributes.COLOR, ChunkShaderBindingPoints.ATTRIBUTE_COLOR, COLOR_OFFSET)
                .addElement(DefaultChunkMeshAttributes.TEXTURE, ChunkShaderBindingPoints.ATTRIBUTE_TEXTURE,
                        TEXTURE_OFFSET)
                .addElement(DefaultChunkMeshAttributes.LIGHT_MATERIAL_INDEX,
                        ChunkShaderBindingPoints.ATTRIBUTE_LIGHT_MATERIAL_INDEX, LIGHT_OFFSET);
        for (int index = 0; index < TERRAIN_ATTRIBUTES.size(); index++) {
            TerrainAttribute attribute = TERRAIN_ATTRIBUTES.get(index);
            builder.addElement(toSodiumAttribute(attribute), FIRST_TERRAIN_ATTRIBUTE_LOCATION + index,
                    attribute.offsetInVertex());
        }
        return builder.build();
    }

    private static VertexFormatAttribute toSodiumAttribute(TerrainAttribute attribute) {
        GlVertexAttributeFormat componentFormat = new GlVertexAttributeFormat(attribute.componentType().glType(),
                attribute.componentType().sizeBytes());
        return new VertexFormatAttribute(attribute.name(), componentFormat, attribute.componentCount(),
                attribute.interpretation().isNormalized(), attribute.interpretation().isInteger());
    }
}
//#endif
