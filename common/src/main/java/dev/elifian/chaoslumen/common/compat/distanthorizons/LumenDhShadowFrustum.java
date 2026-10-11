package dev.elifian.chaoslumen.common.compat.distanthorizons;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

final class LumenDhShadowFrustum implements IDhApiCullingFrustum {
    private final FrustumIntersection frustum = new FrustumIntersection();
    private final Matrix4f viewProjection = new Matrix4f();
    private double cameraX;
    private double cameraY;
    private double cameraZ;
    private int minY;
    private int maxY;
    private double vanillaReach;

    void set(Matrix4fc modelView, Matrix4fc projection, Vec3 camera, int vanillaReach) {
        this.frustum.set(projection.mul(modelView, this.viewProjection));
        this.cameraX = camera.x;
        this.cameraY = camera.y;
        this.cameraZ = camera.z;
        this.vanillaReach = vanillaReach;
    }

    @Override
    public void update(int worldMinY, int worldMaxY, DhApiMat4f dhViewProjection) {
        this.minY = worldMinY;
        this.maxY = worldMaxY;
    }

    @Override
    public boolean intersects(int blockMinX, int blockMinZ, int blockWidth, int detailLevel) {
        double minX = blockMinX - this.cameraX;
        double minZ = blockMinZ - this.cameraZ;
        double maxX = minX + blockWidth;
        double maxZ = minZ + blockWidth;
        boolean isUnderVanillaTerrain = minX >= -this.vanillaReach && maxX <= this.vanillaReach
                && minZ >= -this.vanillaReach && maxZ <= this.vanillaReach;
        return !isUnderVanillaTerrain && this.frustum.testAab((float) minX, (float) (this.minY - this.cameraY),
                (float) minZ, (float) maxX, (float) (this.maxY - this.cameraY), (float) maxZ);
    }
}
