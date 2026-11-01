package dev.elifian.avel.common.runtime.frame;

import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class AvelLightChanges {
    private static final double NEAR_DISTANCE_SQUARED = 48.0 * 48.0;
    private static final long HOLD_NANOS = 250_000_000L;
    private static final long FADE_NANOS = 400_000_000L;

    private static long lastNearChangeNanos;
    private static boolean hasNearChange;

    private AvelLightChanges() {
    }

    public static void onBlockChanged(BlockGetter level, BlockPos position, BlockState oldState, BlockState newState) {
        if (!changesLight(level, position, oldState, newState)) return;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getPosition().distanceToSqr(Vec3.atCenterOf(position)) > NEAR_DISTANCE_SQUARED) {
            return;
        }
        lastNearChangeNanos = ChaosClock.nanos();
        hasNearChange = true;
    }

    private static boolean changesLight(BlockGetter level, BlockPos position, BlockState oldState, BlockState newState) {
        return oldState != newState && (oldState.getLightEmission() != newState.getLightEmission() || changesLightBlocking(level, position, oldState, newState) || changesSkylightPropagation(level, position, oldState, newState));
    }

    private static boolean changesLightBlocking(BlockGetter level, BlockPos position, BlockState oldState, BlockState newState) {
        //#if MC >= 26.3
        //$$ return oldState.getLightDampening() != newState.getLightDampening();
        //#else
        return oldState.getLightBlock(level, position) != newState.getLightBlock(level, position);
        //#endif
    }

    private static boolean changesSkylightPropagation(BlockGetter level, BlockPos position, BlockState oldState, BlockState newState) {
        //#if MC >= 26.3
        //$$ return oldState.propagatesSkylightDown() != newState.propagatesSkylightDown();
        //#else
        return oldState.propagatesSkylightDown(level, position) != newState.propagatesSkylightDown(level, position);
        //#endif
    }

    public static float relight() {
        if (!hasNearChange) return 0.0F;
        long elapsed = ChaosClock.nanos() - lastNearChangeNanos;
        if (elapsed <= HOLD_NANOS) return 1.0F;
        float fade = 1.0F - (float) (elapsed - HOLD_NANOS) / FADE_NANOS;
        if (fade <= 0.0F) {
            hasNearChange = false;
            return 0.0F;
        }
        return fade;
    }
}
