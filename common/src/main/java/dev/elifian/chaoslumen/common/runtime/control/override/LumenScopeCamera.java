package dev.elifian.chaoslumen.common.runtime.control.override;

import dev.elifian.chaoslumen.common.api.control.LumenScope;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

public final class LumenScopeCamera implements LumenScope.Camera {
    private final BlockPos.MutableBlockPos cameraBlock = new BlockPos.MutableBlockPos();
    private ClientLevel level;
    private Vec3 position = Vec3.ZERO;
    private FogType fogType = FogType.NONE;
    private Holder<Biome> biome;
    private FluidState fluid;

    public static LumenScopeCamera capture(ClientLevel level, Camera camera, LumenScopeCamera reuse) {
        if (level == null || camera == null) {
            return null;
        }
        LumenScopeCamera snapshot = reuse == null ? new LumenScopeCamera() : reuse;
        snapshot.level = level;
        snapshot.position = camera.getPosition();
        snapshot.fogType = camera.getFluidInCamera();
        snapshot.cameraBlock.set(snapshot.position.x, snapshot.position.y, snapshot.position.z);
        snapshot.biome = null;
        snapshot.fluid = null;
        return snapshot;
    }

    @Override
    public ResourceKey<Level> dimension() {
        return this.level.dimension();
    }

    @Override
    public Holder<Biome> biome() {
        if (this.biome == null) {
            this.biome = this.level.getBiome(this.cameraBlock);
        }
        return this.biome;
    }

    @Override
    public Vec3 position() {
        return this.position;
    }

    @Override
    public FogType fogType() {
        return this.fogType;
    }

    @Override
    public FluidState fluid() {
        if (this.fluid == null) {
            this.fluid = submergingFluid(this.level, this.position);
        }
        return this.fluid;
    }

    public static FluidState submergingFluid(Level level, Vec3 position) {
        BlockPos cameraBlock = BlockPos.containing(position);
        FluidState fluidAtCamera = level.getFluidState(cameraBlock);
        if (fluidAtCamera.isEmpty()) {
            return fluidAtCamera;
        }
        double surfaceY = cameraBlock.getY() + fluidAtCamera.getHeight(level, cameraBlock);
        return position.y < surfaceY ? fluidAtCamera : Fluids.EMPTY.defaultFluidState();
    }
}
