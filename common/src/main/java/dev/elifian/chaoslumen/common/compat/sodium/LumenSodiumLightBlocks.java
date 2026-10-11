package dev.elifian.chaoslumen.common.compat.sodium;

import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
//#else
//$$ import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadFacing;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class LumenSodiumLightBlocks {
    private static final int SECTION_MASK = 15;
    private static final float QUAD_INSET = 0.25f;
    private static final int SKY_LIGHT_SHIFT = 20;
    private static final int BLOCK_LIGHT_SHIFT = 4;
    private static final ThreadLocal<ChunkVertexEncoder.Vertex[]> QUAD =
            ThreadLocal.withInitial(ChunkVertexEncoder.Vertex::uninitializedQuad);

    private LumenSodiumLightBlocks() {
    }

    public static void voxelize(ChunkBuildBuffers buffers, BlockState state, BlockPos pos) {
        if (!(state.getBlock() instanceof LightBlock) || !LumenWorld.voxelizesLightBlocks()) {
            return;
        }
        int emission = state.getLightEmission();
        ChunkVertexEncoder.Vertex[] quad = QUAD.get();
        for (ChunkVertexEncoder.Vertex vertex : quad) {
            vertex.x = (pos.getX() & SECTION_MASK) + QUAD_INSET;
            vertex.y = (pos.getY() & SECTION_MASK) + QUAD_INSET;
            vertex.z = (pos.getZ() & SECTION_MASK) + QUAD_INSET;
            vertex.u = 0.0f;
            vertex.v = 0.0f;
            vertex.color = 0;
//#if MC >= 1.21.1
            vertex.ao = 1.0f;
//#endif
            vertex.light = emission << BLOCK_LIGHT_SHIFT | emission << SKY_LIGHT_SHIFT;
        }
        LumenTerrainVertex.beginBlock(state, pos.getX(), pos.getY(), pos.getZ());
        try {
            buffers.get(DefaultMaterials.CUTOUT_MIPPED).getVertexBuffer(ModelQuadFacing.UNASSIGNED)
                    .push(quad, DefaultMaterials.CUTOUT_MIPPED);
        } finally {
            LumenTerrainVertex.endBlock();
        }
    }
}
