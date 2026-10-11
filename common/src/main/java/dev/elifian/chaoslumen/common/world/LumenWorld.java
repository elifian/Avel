package dev.elifian.chaoslumen.common.world;

import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import net.minecraft.client.renderer.ShaderInstance;

public final class LumenWorld {
    private static final LumenRuntime INACTIVE = new InactiveRuntime();

    private static volatile LumenRuntime runtime = INACTIVE;
    private static volatile LumenWorldControl control = LumenWorldControl.NONE;

    private LumenWorld() {
    }

    public static LumenRuntime runtime() {
        return runtime;
    }

    public static void install(LumenRuntime replacement) {
        runtime = replacement == null ? INACTIVE : replacement;
    }

    public static LumenWorldControl control() {
        return control;
    }

    public static void installControl(LumenWorldControl replacement) {
        control = replacement == null ? LumenWorldControl.NONE : replacement;
    }

    public static boolean isActive() {
        return runtime.isActive();
    }

    public static boolean isInstalled() {
        return runtime != INACTIVE;
    }

    public static boolean hasSeparateAo() {
        return runtime.hasSeparateAo();
    }

    public static boolean hasDirectionalShading() {
        return runtime.hasDirectionalShading();
    }

    public static boolean voxelizesLightBlocks() {
        return runtime.voxelizesLightBlocks();
    }

    public static boolean hasFrustumCulling() {
        return runtime.hasFrustumCulling();
    }

    public static boolean separatesEntityDraws() {
        return runtime.separatesEntityDraws();
    }

    public static boolean writesWeatherDepth() {
        return runtime.writesWeatherDepth();
    }

    private static final class InactiveRuntime implements LumenRuntime {
        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public void enterPhase(LumenWorldPhase phase, LumenFrameInput frameInput) {
        }

        @Override
        public boolean applyVanillaShader(ShaderInstance shader) {
            return false;
        }

        @Override
        public void releaseVanillaShader() {
        }

        @Override
        public boolean isRenderingShadow() {
            return false;
        }

        @Override
        public boolean shouldDrawClouds() {
            return true;
        }

        @Override
        public boolean shouldDrawSkyObject(SkyObject object) {
            return true;
        }

        @Override
        public boolean shouldDrawOverlay(Overlay overlay) {
            return true;
        }

        @Override
        public LumenTerrainProgram terrainProgram(TerrainLayer layer) {
            return null;
        }
    }
}
