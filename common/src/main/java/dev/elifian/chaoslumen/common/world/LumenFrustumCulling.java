package dev.elifian.chaoslumen.common.world;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class LumenFrustumCulling {
    private static final float UNBOUNDED_EXTENT = 3.0e7f;
    private static final Frustum EVERYTHING_VISIBLE = new Frustum(new Matrix4f(), new Matrix4f().setOrtho(
            -UNBOUNDED_EXTENT, UNBOUNDED_EXTENT, -UNBOUNDED_EXTENT, UNBOUNDED_EXTENT,
            -UNBOUNDED_EXTENT, UNBOUNDED_EXTENT));

    private LumenFrustumCulling() {
    }

    public static Frustum cullingFrustum(Frustum frustum, Vec3 camera) {
        if (LumenWorld.hasFrustumCulling()) {
            return frustum;
        }
        EVERYTHING_VISIBLE.prepare(camera.x, camera.y, camera.z);
        return EVERYTHING_VISIBLE;
    }
}
