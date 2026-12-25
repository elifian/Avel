package dev.elifian.avel.common.world;

import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class AvelFrustumCulling {
    private static final float UNBOUNDED_EXTENT = 3.0e7f;
    private static final Frustum EVERYTHING_VISIBLE = new Frustum(new Matrix4f(), new Matrix4f().setOrtho(-UNBOUNDED_EXTENT, UNBOUNDED_EXTENT, -UNBOUNDED_EXTENT, UNBOUNDED_EXTENT, -UNBOUNDED_EXTENT, UNBOUNDED_EXTENT));

    private AvelFrustumCulling() {
    }

    public static Frustum cullingFrustum(Frustum frustum, Vec3 camera) {
        if (AvelWorld.hasFrustumCulling()) return frustum;
        EVERYTHING_VISIBLE.prepare(camera.x, camera.y, camera.z);
        return EVERYTHING_VISIBLE;
    }
}
