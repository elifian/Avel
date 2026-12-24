package dev.elifian.avel.common.compat.sodium;

import dev.elifian.avel.common.compat.sodium.shadow.AvelSodiumShadow;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.runtime.host.AvelTerrainBackend;
import dev.elifian.avel.common.runtime.shadow.AvelShadowCasterBounds;
import java.util.function.Consumer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4fc;

public final class AvelSodiumTerrainBackend implements AvelTerrainBackend {
    @Override
    public boolean isPresent() {
        return true;
    }

    @Override
    public boolean usesExtendedVertexFormat() {
        return AvelSodiumCompat.usesExtendedVertexFormat();
    }

    @Override
    public boolean beginShadowTerrain(Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        return AvelSodiumShadow.beginShadowPass(modelView, projection, cameraX, cameraY, cameraZ, bounds);
    }

    @Override
    public void renderOpaqueShadowTerrain(int regionHalf) {
        AvelSodiumShadow.drawOpaqueLayers(regionHalf);
    }

    @Override
    public void renderTranslucentShadowTerrain() {
        AvelSodiumShadow.drawTranslucentLayer();
    }

    @Override
    public void endShadowTerrain() {
        AvelSodiumShadow.endShadowPass();
    }

    @Override
    public void leaveLevel() {
        AvelSodiumShadow.forgetLevel();
//#if MC >= 1.21.1 && MC < 26.3
        AvelFarLeaves.forgetLevel();
//#endif
    }

    @Override
    public boolean isSectionMeshed(int x, int y, int z) {
        return AvelSodiumSections.isBuilt(x, y, z);
    }

    @Override
    public boolean forEachBlockEntity(int x, int y, int z, Consumer<BlockEntity> action) {
        return AvelSodiumSections.forEachBlockEntity(x, y, z, action);
    }

    @Override
    public boolean isColumnDrawn(int minX, int minZ, int minY, int maxY) {
        return AvelSodiumSections.isDrawn(minX, minZ, minY, maxY);
    }

    @Override
    public AvelVertexLayout terrainVertexLayout() {
//#if MC >= 26.3
        //$$ return AvelSodiumTerrain.terrainVertexLayout();
//#else
        return AvelSodiumProgramTakeover.terrainVertexLayout();
//#endif
    }
}
