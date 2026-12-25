package dev.elifian.avel.common.runtime.host;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import org.jetbrains.annotations.Nullable;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.runtime.draw.host.AvelHostDraw;
//#else
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

public final class AvelWorld {
    private static final AvelRuntime INACTIVE = new InactiveRuntime();

    private static volatile AvelRuntime runtime = INACTIVE;
    private static volatile AvelWorldControl control = AvelWorldControl.NONE;
    private static volatile AvelTerrainBackend terrainBackend = AvelTerrainBackend.NONE;

    private AvelWorld() {
    }

    public static AvelRuntime runtime() {
        return runtime;
    }

    public static void install(AvelRuntime replacement) {
        runtime = replacement == null ? INACTIVE : replacement;
    }

    public static AvelWorldControl control() {
        return control;
    }

    public static void installControl(AvelWorldControl replacement) {
        control = replacement == null ? AvelWorldControl.NONE : replacement;
    }

    public static AvelTerrainBackend terrainBackend() {
        return terrainBackend;
    }

    public static void installTerrainBackend(AvelTerrainBackend replacement) {
        terrainBackend = replacement;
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

    private static final class InactiveRuntime implements AvelRuntime {
        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public void enterPhase(AvelWorldPhase phase, AvelFrameInput frameInput) {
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
        public @Nullable AvelSceneDraws terrainDraws(TerrainLayer layer) {
            return null;
        }

//#if MC >= 26.3
        //$$ @Override
        //$$ public boolean takeOverDraw(AvelHostDraw draw) {
            //$$ return false;
        //$$ }
//$$
        //$$ @Override
        //$$ public boolean takesOverTerrainDraws() {
            //$$ return false;
        //$$ }
//#else
        @Override
        public boolean applyVanillaShader(ShaderInstance shader, VertexFormat boundFormat) {
            return false;
        }

        @Override
        public void releaseVanillaShader() {
        }
//#endif
    }
}
