package dev.elifian.chaoslumen.common.runtime.frame;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public final class LumenLightChanges {
    private static final double NEAR_DISTANCE_SQUARED = 48.0 * 48.0;
    private static final long HOLD_NANOS = 250_000_000L;
    private static final long FADE_NANOS = 400_000_000L;

    private static long lastNearChangeNanos;
    private static boolean hasNearChange;

    private LumenLightChanges() {
    }

    public static void onBlockChanged(BlockGetter level, BlockPos position, BlockState oldState,
            BlockState newState) {
        if (!changesLight(level, position, oldState, newState)) {
            return;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized()
                || camera.getPosition().distanceToSqr(position.getCenter()) > NEAR_DISTANCE_SQUARED) {
            return;
        }
        lastNearChangeNanos = System.nanoTime();
        hasNearChange = true;
    }

    private static boolean changesLight(BlockGetter level, BlockPos position, BlockState oldState,
            BlockState newState) {
        return oldState != newState && (oldState.getLightEmission() != newState.getLightEmission()
                || oldState.getLightBlock(level, position) != newState.getLightBlock(level, position)
                || oldState.propagatesSkylightDown(level, position) != newState.propagatesSkylightDown(level,
                        position));
    }

    public static float relight() {
        if (!hasNearChange) {
            return 0.0F;
        }
        long elapsed = System.nanoTime() - lastNearChangeNanos;
        if (elapsed <= HOLD_NANOS) {
            return 1.0F;
        }
        float fade = 1.0F - (float) (elapsed - HOLD_NANOS) / FADE_NANOS;
        if (fade <= 0.0F) {
            hasNearChange = false;
            return 0.0F;
        }
        return fade;
    }
}
