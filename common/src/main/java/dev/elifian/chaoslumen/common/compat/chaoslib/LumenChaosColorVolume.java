package dev.elifian.chaoslumen.common.compat.chaoslib;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import dev.elifian.chaoslib.common.gpu.backend.ChaosGpuWorldLightVolumeStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class LumenChaosColorVolume {
    private static final int NO_TEXTURE = 0;
    private static final int GLSL_TRUE = 1;
    private static final int GLSL_FALSE = 0;

    private final Vector3f cameraOffset = new Vector3f();
    private final Vector3f size = new Vector3f();
    private final Vector3f ringOffset = new Vector3f();
    private int textureId = NO_TEXTURE;
    private boolean hasColorVoxels;

    static boolean isSupported() {
        return ChaosGpuWorldLightVolumeStorage.isSupported();
    }

    void refresh() {
        ChaosGpuTexture texture = isReadyThisFrame() ? ChaosGpuWorldLightVolumeStorage.getColorTexture() : null;
        this.textureId = texture == null ? NO_TEXTURE : ChaosGlInterop.id(texture);
        if (this.textureId == NO_TEXTURE) {
            this.size.zero();
            this.hasColorVoxels = false;
            return;
        }
        int sizeX = ChaosGpuWorldLightVolumeStorage.getVolumeSizeX();
        int sizeY = ChaosGpuWorldLightVolumeStorage.getVolumeSizeY();
        int sizeZ = ChaosGpuWorldLightVolumeStorage.getVolumeSizeZ();
        int originX = ChaosGpuWorldLightVolumeStorage.getBlockOriginX();
        int originY = ChaosGpuWorldLightVolumeStorage.getBlockOriginY();
        int originZ = ChaosGpuWorldLightVolumeStorage.getBlockOriginZ();
        Vec3 camera = ChaosGpuWorldLightVolumeStorage.getLastCameraPos();
        this.cameraOffset.set(camera.x - originX, camera.y - originY, camera.z - originZ);
        this.size.set(sizeX, sizeY, sizeZ);
        this.ringOffset.set(Math.floorMod(originX, sizeX), Math.floorMod(originY, sizeY), Math.floorMod(originZ, sizeZ));
        this.hasColorVoxels = ChaosGpuWorldLightVolumeStorage.hasColorVoxels();
    }

    Vector3fc cameraOffset() {
        return this.cameraOffset;
    }

    Vector3fc size() {
        return this.size;
    }

    Vector3fc ringOffset() {
        return this.ringOffset;
    }

    int textureId() {
        return this.textureId;
    }

    boolean hasColorVoxels() {
        return this.hasColorVoxels;
    }

    int hasColorVoxelsFlag() {
        return this.hasColorVoxels ? GLSL_TRUE : GLSL_FALSE;
    }

    private static boolean isReadyThisFrame() {
        return Minecraft.getInstance().level != null && ChaosGpuWorldLightVolumeStorage.isSupported()
                && ChaosGpuWorldLightVolumeStorage.ensureColorVolumeReady();
    }
}
