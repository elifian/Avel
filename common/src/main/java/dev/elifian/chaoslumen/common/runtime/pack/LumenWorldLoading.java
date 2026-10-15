package dev.elifian.chaoslumen.common.runtime.pack;

import com.mojang.serialization.Dynamic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;

public final class LumenWorldLoading {
    private static final String PLAYER_DIMENSION_TAG = "Dimension";

    public record JoiningDimension(ResourceLocation dimension, ResourceLocation effects) {
    }

    private LumenWorldLoading() {
    }

    public static boolean isLoadingScreenShown() {
        Screen screen = Minecraft.getInstance().screen;
        return screen instanceof LevelLoadingScreen || screen instanceof ReceivingLevelScreen;
    }

    public static JoiningDimension singleplayerJoiningDimension() {
        Minecraft minecraft = Minecraft.getInstance();
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (minecraft.level != null || server == null || !(minecraft.screen instanceof LevelLoadingScreen)) {
            return null;
        }
        ResourceKey<Level> dimension = savedPlayerDimension(server.getWorldData().getLoadedPlayerTag());
        LevelStem stem = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM)
                .get(dimension.location());
        if (stem == null) {
            return null;
        }
        return new JoiningDimension(dimension.location(), stem.type().value().effectsLocation());
    }

    private static ResourceKey<Level> savedPlayerDimension(CompoundTag player) {
        if (player == null || !player.contains(PLAYER_DIMENSION_TAG)) {
            return Level.OVERWORLD;
        }
        return DimensionType.parseLegacy(new Dynamic<>(NbtOps.INSTANCE, player.get(PLAYER_DIMENSION_TAG)))
                .result()
                .orElse(Level.OVERWORLD);
    }
}
