package dev.elifian.avel.common.world.terrain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.elifian.avel.common.world.render.AvelShadowEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.rendertype.RenderTypes;
//$$ import net.minecraft.data.AtlasIds;
//#endif

/**
 * Closes the edge of the loaded terrain in the shadow map with walls from the bottom of the world up to the heightmap,
 * so sunlight that would travel underground past the drawn sections does not reach caves. Walls are cut into short
 * pieces because packs distort shadow positions per vertex, and a long quad would cut straight across the curved map.
 */
public final class AvelShadowSkirt {
    private static final int CHUNK_SIZE = 16;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float NEAR_CLIP_DEPTH = -0.999f;
    private static final int PIECE_WIDTH = 2;
    private static final int PIECE_HEIGHT = 16;

    private final ClientLevel level;
    private final Vec3 camera;
    private final float depthX;
    private final float depthY;
    private final float depthZ;
    private final float depthOffset;
    private final float lightLengthSquared;
    private final float maxViewDepth;
    private final int bottomY;
    private final float spriteU;
    private final float spriteV;
    private PoseStack.Pose pose;
    private VertexConsumer consumer;

    private AvelShadowSkirt(ClientLevel level, Matrix4fc modelView, Matrix4fc projection, Vec3 camera, TextureAtlasSprite sprite) {
        this.level = level;
        this.camera = camera;
        this.depthX = modelView.m02();
        this.depthY = modelView.m12();
        this.depthZ = modelView.m22();
        this.depthOffset = modelView.m32();
        this.lightLengthSquared = this.depthX * this.depthX + this.depthY * this.depthY + this.depthZ * this.depthZ;
        boolean isOrthographic = projection.m23() == 0.0f;
        this.maxViewDepth = isOrthographic ? (NEAR_CLIP_DEPTH - projection.m32()) / projection.m22() : Float.POSITIVE_INFINITY;
        this.bottomY = level.getMinBuildHeight();
        this.spriteU = (sprite.getU0() + sprite.getU1()) * 0.5f;
        this.spriteV = (sprite.getV0() + sprite.getV1()) * 0.5f;
    }

    public static void render(Matrix4fc modelView, Matrix4fc projection, Vec3 camera, double reach) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !level.dimensionType().hasSkyLight()) return;
        int chunkRadius = (int) Math.min(minecraft.options.getEffectiveRenderDistance(), reach / CHUNK_SIZE);
        if (chunkRadius <= 0) return;
        AvelShadowSkirt skirt = new AvelShadowSkirt(level, modelView, projection, camera, blockAtlas(minecraft).getSprite(MissingTextureAtlasSprite.getLocation()));
        AvelShadowEntities.renderCustomCasters(modelView, projection, solidBlockType(), (pose, consumer) -> skirt.emitWalls(pose, consumer, chunkRadius));
    }

    private void emitWalls(PoseStack.Pose pose, VertexConsumer consumer, int chunkRadius) {
        this.pose = pose;
        this.consumer = consumer;
        int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(this.camera.x));
        int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(this.camera.z));
        int minX = (centerChunkX - chunkRadius) * CHUNK_SIZE;
        int maxX = (centerChunkX + chunkRadius + 1) * CHUNK_SIZE;
        int minZ = (centerChunkZ - chunkRadius) * CHUNK_SIZE;
        int maxZ = (centerChunkZ + chunkRadius + 1) * CHUNK_SIZE;
        emitWallAlongX(minX, maxX, minZ, minZ, -1.0f);
        emitWallAlongX(minX, maxX, maxZ, maxZ - 1, 1.0f);
        emitWallAlongZ(minZ, maxZ, minX, minX, -1.0f);
        emitWallAlongZ(minZ, maxZ, maxX, maxX - 1, 1.0f);
    }

    private void emitWallAlongX(int minX, int maxX, int wallZ, int columnZ, float normalZ) {
        int runStart = minX;
        int runTop = surfaceTop(minX, columnZ);
        for (int x = minX + 1; x <= maxX; x++) {
            int top = x < maxX ? surfaceTop(x, columnZ) : Integer.MIN_VALUE;
            if (top == runTop) continue;
            emitQuad(runStart, wallZ, x, wallZ, runTop, 0.0f, normalZ);
            runStart = x;
            runTop = top;
        }
    }

    private void emitWallAlongZ(int minZ, int maxZ, int wallX, int columnX, float normalX) {
        int runStart = minZ;
        int runTop = surfaceTop(columnX, minZ);
        for (int z = minZ + 1; z <= maxZ; z++) {
            int top = z < maxZ ? surfaceTop(columnX, z) : Integer.MIN_VALUE;
            if (top == runTop) continue;
            emitQuad(wallX, runStart, wallX, z, runTop, normalX, 0.0f);
            runStart = z;
            runTop = top;
        }
    }

    private int surfaceTop(int x, int z) {
        if (!this.level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) return this.level.getSeaLevel();
        return this.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    private void emitQuad(float startX, float startZ, float endX, float endZ, int top, float normalX, float normalZ) {
        if (top <= this.bottomY) return;
        int columns = Mth.ceil(Math.max(Math.abs(endX - startX), Math.abs(endZ - startZ)) / PIECE_WIDTH);
        for (int column = 0; column < columns; column++) {
            float fromX = Mth.lerp((float) column / columns, startX, endX);
            float fromZ = Mth.lerp((float) column / columns, startZ, endZ);
            float toX = Mth.lerp((float) (column + 1) / columns, startX, endX);
            float toZ = Mth.lerp((float) (column + 1) / columns, startZ, endZ);
            for (int bottom = this.bottomY; bottom < top; bottom += PIECE_HEIGHT) {
                emitPiece(fromX, fromZ, toX, toZ, bottom, Math.min(bottom + PIECE_HEIGHT, top), normalX, normalZ);
            }
        }
    }

    private void emitPiece(float startX, float startZ, float endX, float endZ, int bottom, int top, float normalX, float normalZ) {
        emitVertex(startX, bottom, startZ, normalX, normalZ);
        emitVertex(startX, top, startZ, normalX, normalZ);
        emitVertex(endX, top, endZ, normalX, normalZ);
        emitVertex(endX, bottom, endZ, normalX, normalZ);
        emitVertex(endX, bottom, endZ, -normalX, -normalZ);
        emitVertex(endX, top, endZ, -normalX, -normalZ);
        emitVertex(startX, top, startZ, -normalX, -normalZ);
        emitVertex(startX, bottom, startZ, -normalX, -normalZ);
    }

    private void emitVertex(float worldX, float worldY, float worldZ, float normalX, float normalZ) {
        float x = (float) (worldX - this.camera.x);
        float y = (float) (worldY - this.camera.y);
        float z = (float) (worldZ - this.camera.z);
        float overshoot = (this.depthX * x + this.depthY * y + this.depthZ * z + this.depthOffset - this.maxViewDepth) / this.lightLengthSquared;
        if (overshoot > 0.0f) {
            x -= this.depthX * overshoot;
            y -= this.depthY * overshoot;
            z -= this.depthZ * overshoot;
        }
        //#if MC >= 1.21.1
        this.consumer.addVertex(this.pose, x, y, z).setColor(WHITE).setUv(this.spriteU, this.spriteV).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(this.pose, normalX, 0.0f, normalZ);
        //#else
        //$$ this.consumer.vertex(this.pose.pose(), x, y, z).color(WHITE).uv(this.spriteU, this.spriteV).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(this.pose.normal(), normalX, 0.0f, normalZ).endVertex();
        //#endif
    }

    private static TextureAtlas blockAtlas(Minecraft minecraft) {
        //#if MC >= 26.3
        //$$ return minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        //#else
        return minecraft.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        //#endif
    }

    //#if MC >= 26.3
    //$$ private static RenderType solidBlockType() {
        //$$ return RenderTypes.entitySolid(TextureAtlas.LOCATION_BLOCKS);
    //$$ }
    //#else
    private static RenderType solidBlockType() {
        return RenderType.entitySolid(TextureAtlas.LOCATION_BLOCKS);
    }
    //#endif
}
