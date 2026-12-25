package dev.elifian.avel.common.runtime.host;

import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.runtime.shadow.AvelShadowCasterBounds;
import dev.elifian.avel.common.runtime.shadow.AvelVanillaTerrain;
import java.util.function.Consumer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4fc;

/** Terrain renderer that replaces vanilla's chunk drawing. The defaults describe vanilla terrain, which has no backend. */
public interface AvelTerrainBackend {
    int ALL_SHADOW_REGIONS = -1;
    int FIRST_SHADOW_REGION_HALF = 0;
    int SECOND_SHADOW_REGION_HALF = 1;
    AvelTerrainBackend NONE = new AvelTerrainBackend() {
    };

    default boolean isPresent() {
        return false;
    }

    default boolean usesExtendedVertexFormat() {
        return false;
    }

    /** Returns whether the backend draws the shadow terrain, so the caller must end the pass. */
    default boolean beginShadowTerrain(Matrix4fc modelView, Matrix4fc projection, double cameraX, double cameraY, double cameraZ, AvelShadowCasterBounds bounds) {
        return false;
    }

    default void renderOpaqueShadowTerrain(int regionHalf) {
    }

    default void renderTranslucentShadowTerrain() {
    }

    default void endShadowTerrain() {
    }

    /** The player left the level; the backend drops what it keeps of it. Render thread. */
    default void leaveLevel() {
    }

    /** Without a backend every section counts as meshed. */
    default boolean isSectionMeshed(int x, int y, int z) {
        return true;
    }

    /** Visits the block entities the section's latest mesh leaves to their renderers; false for a section with no mesh yet. Render thread. */
    default boolean forEachBlockEntity(int x, int y, int z, Consumer<BlockEntity> action) {
        return AvelVanillaTerrain.forEachBlockEntity(x, y, z, action);
    }

    /** Whether the backend drew any section of the column between the block heights in its latest visibility search; true without a backend. */
    default boolean isColumnDrawn(int minX, int minZ, int minY, int maxY) {
        return true;
    }

    /** Vertex layout of the backend's terrain; only asked while {@link #isPresent()}. */
    default AvelVertexLayout terrainVertexLayout() {
        throw new UnsupportedOperationException("No terrain backend installed");
    }
}
