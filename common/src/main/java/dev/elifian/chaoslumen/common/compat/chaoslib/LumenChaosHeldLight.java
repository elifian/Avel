package dev.elifian.chaoslumen.common.compat.chaoslib;

import dev.elifian.chaoslib.common.api.block.ChaosRetainedBlock;
import dev.elifian.chaoslib.common.api.light.ChaosLightEmitter;
import dev.elifian.chaoslib.common.api.light.ChaosLightRegistry;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenHeldBlocks;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector4f;
import org.joml.Vector4fc;

final class LumenChaosHeldLight {
    private static final int NO_LIGHT = 0;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int BLUE_SHIFT = 0;
    private static final int CHANNEL_MASK = 0xFF;
    private static final float CHANNEL_MAX = CHANNEL_MASK;

    private final Vector4f mainHand = new Vector4f();
    private final Vector4f offHand = new Vector4f();

    void refresh() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !LumenWorld.runtime().allowsDynamicHandLight()) {
            this.mainHand.zero();
            this.offHand.zero();
            return;
        }
        writeColoredLight(this.mainHand, player.getMainHandItem());
        writeColoredLight(this.offHand, player.getOffhandItem());
    }

    Vector4fc mainHand() {
        return this.mainHand;
    }

    Vector4fc offHand() {
        return this.offHand;
    }

    boolean isLit() {
        return this.mainHand.w() > NO_LIGHT || this.offHand.w() > NO_LIGHT;
    }

    private static void writeColoredLight(Vector4f target, ItemStack stack) {
        BlockState state = LumenHeldBlocks.placedState(stack);
        int lightLevel = state == null ? NO_LIGHT : state.getLightEmission();
        int color = lightLevel == NO_LIGHT ? ChaosLightEmitter.NONE : emittedColor(state);
        if (color == ChaosLightEmitter.NONE) {
            target.set(1.0f, 1.0f, 1.0f, lightLevel);
            return;
        }
        target.set(channel(color, RED_SHIFT), channel(color, GREEN_SHIFT), channel(color, BLUE_SHIFT), lightLevel);
    }

    private static int emittedColor(BlockState state) {
        int color = ChaosLightRegistry.emittedColor(state);
        if (color != ChaosLightEmitter.NONE || !(state.getBlock() instanceof ChaosRetainedBlock retained)) {
            return color;
        }
        int ownColor = retained.getLightColor(state);
        return ownColor == ChaosRetainedBlock.NO_LIGHT_COLOR ? ChaosLightEmitter.NONE : ownColor;
    }

    private static float channel(int rgb, int shift) {
        return ((rgb >> shift) & CHANNEL_MASK) / CHANNEL_MAX;
    }
}
