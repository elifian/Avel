package dev.elifian.avel.common.compat.chaoslib;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
//#endif
import dev.elifian.chaoslib.common.gpu.backend.ChaosGpuWorldLightVolumeStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class AvelChaosColorVolume {
//#if MC < 26.3
    private static final int NO_TEXTURE = 0;
//#endif
    private static final int GLSL_TRUE = 1;
    private static final int GLSL_FALSE = 0;

    private final Vector3f cameraOffset = new Vector3f();
    private final Vector3f size = new Vector3f();
    private final Vector3f origin = new Vector3f();
//#if MC >= 26.3
    //$$ private ChaosGpuTexture texture;
//#else
    private int textureId = NO_TEXTURE;
//#endif
    private boolean hasColorVoxels;

    static boolean isSupported() {
        return ChaosGpuWorldLightVolumeStorage.isSupported();
    }

    void refresh() {
        ChaosGpuTexture texture = isReadyThisFrame() ? ChaosGpuWorldLightVolumeStorage.getColorTexture() : null;
//#if MC >= 26.3
        //$$ this.texture = texture;
//#else
        this.textureId = texture == null ? NO_TEXTURE : ChaosGlInterop.id(texture);
//#endif
        if (texture == null) {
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
        this.origin.set(originX, originY, originZ);
        this.hasColorVoxels = ChaosGpuWorldLightVolumeStorage.hasColorVoxels();
    }

    Vector3fc cameraOffset() {
        return this.cameraOffset;
    }

    Vector3fc size() {
        return this.size;
    }

    Vector3fc origin() {
        return this.origin;
    }

//#if MC >= 26.3
    //$$ ChaosGpuTexture texture() {
        //$$ return this.texture;
    //$$ }
//#else
    int textureId() {
        return this.textureId;
    }
//#endif

    boolean hasColorVoxels() {
        return this.hasColorVoxels;
    }

    int hasColorVoxelsFlag() {
        return this.hasColorVoxels ? GLSL_TRUE : GLSL_FALSE;
    }

    private static boolean isReadyThisFrame() {
        return Minecraft.getInstance().level != null && ChaosGpuWorldLightVolumeStorage.isSupported() && ChaosGpuWorldLightVolumeStorage.ensureColorVolumeReady();
    }
}
