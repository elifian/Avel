//#file-if MC < 26.3
//#if MC < 1.21.1
//$$ package dev.elifian.avel.common.compat.sodium.vertex;
//$$
//$$ import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.CORNERS_PER_QUAD;
//$$
//$$ import dev.elifian.avel.common.config.AvelConfig;
//$$ import dev.elifian.avel.common.runtime.AvelRuntimeManager;
//$$ import dev.elifian.avel.common.runtime.draw.AvelTerrainVertex;
//$$ import dev.elifian.avel.common.runtime.host.AvelWorld;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.terrain.material.Material;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
//$$ import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
//$$
//$$ public final class AvelSodium05ChunkVertexEncoder implements ChunkVertexEncoder {
    //$$ private static final int NO_PENDING_QUAD = -1;
    //$$ private static final int ALPHA_SHIFT = 24;
    //$$ private static final int BLUE_SHIFT = 16;
    //$$ private static final int GREEN_SHIFT = 8;
    //$$ private static final int RED_SHIFT = 0;
    //$$ private static final int CHANNEL_MASK = 0xFF;
    //$$ private static final int CHANNEL_MAX = 255;
    //$$ private static final int ROUND_TO_NEAREST_BIAS = CHANNEL_MAX / 2;
    //$$ private static final int OPAQUE_ALPHA_BITS = 0xFF000000;
//$$
    //$$ private final ChunkVertexEncoder compactEncoder = ChunkMeshFormats.COMPACT.getEncoder();
    //$$ private final AvelTerrainVertex quad = new AvelTerrainVertex();
    //$$ private int writtenCornersOfPendingQuad = NO_PENDING_QUAD;
//$$
    //$$ public void beginQuad(ChunkVertexEncoder.Vertex[] vertices) {
        //$$ if (vertices.length != CORNERS_PER_QUAD) {
            //$$ this.writtenCornersOfPendingQuad = NO_PENDING_QUAD;
            //$$ return;
        //$$ }
        //$$ long currentBlockStamp = AvelTerrainVertex.currentStamp();
        //$$ for (int corner = 0; corner < CORNERS_PER_QUAD; corner++) {
            //$$ ChunkVertexEncoder.Vertex vertex = vertices[corner];
            //$$ this.quad.setCorner(corner, vertex.x, vertex.y, vertex.z, vertex.u, vertex.v, currentBlockStamp);
        //$$ }
        //$$ this.quad.setAxisShortcuts(AvelRuntimeManager.get().setting(AvelConfig.TERRAIN_AXIS_SHORTCUTS));
        //$$ this.writtenCornersOfPendingQuad = 0;
    //$$ }
//$$
    //$$ @Override
    //$$ public long write(long vertexAddress, Material material, ChunkVertexEncoder.Vertex vertex, int sectionIndex) {
        //$$ this.compactEncoder.write(vertexAddress, material, vertex, sectionIndex);
        //$$ if (!AvelWorld.hasSeparateAo()) {
            //$$ AvelChunkVertexWriter.writeColor(vertexAddress, multiplyRgbByAlpha(vertex.color));
        //$$ }
        //$$ writeTerrainAttributes(vertexAddress);
        //$$ return AvelChunkVertexWriter.nextVertexAddress(vertexAddress);
    //$$ }
//$$
    //$$ private void writeTerrainAttributes(long vertexAddress) {
        //$$ if (this.writtenCornersOfPendingQuad == NO_PENDING_QUAD) {
            //$$ AvelChunkVertexWriter.clearTerrainAttributes(vertexAddress);
            //$$ return;
        //$$ }
        //$$ this.writtenCornersOfPendingQuad++;
        //$$ if (this.writtenCornersOfPendingQuad == CORNERS_PER_QUAD) {
            //$$ long quadAddress = AvelChunkVertexWriter.quadAddressFromLastCorner(vertexAddress);
            //$$ AvelChunkVertexWriter.writeTerrainAttributes(this.quad, quadAddress);
            //$$ this.writtenCornersOfPendingQuad = NO_PENDING_QUAD;
        //$$ }
    //$$ }
//$$
    //$$ private static int multiplyRgbByAlpha(int abgrColor) {
        //$$ int alpha = abgrColor >>> ALPHA_SHIFT;
        //$$ int red = multiplyChannel(channel(abgrColor, RED_SHIFT), alpha);
        //$$ int green = multiplyChannel(channel(abgrColor, GREEN_SHIFT), alpha);
        //$$ int blue = multiplyChannel(channel(abgrColor, BLUE_SHIFT), alpha);
        //$$ return OPAQUE_ALPHA_BITS | blue << BLUE_SHIFT | green << GREEN_SHIFT | red << RED_SHIFT;
    //$$ }
//$$
    //$$ private static int channel(int color, int shift) {
        //$$ return color >>> shift & CHANNEL_MASK;
    //$$ }
//$$
    //$$ private static int multiplyChannel(int channel, int factor) {
        //$$ return (channel * factor + ROUND_TO_NEAREST_BIAS) / CHANNEL_MAX;
    //$$ }
//$$ }
//#endif
