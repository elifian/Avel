package dev.elifian.avel.common.runtime.pack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
//#if MC >= 26.3
//$$ import com.mojang.authlib.GameProfile;
//$$ import net.minecraft.server.players.NameAndId;
//#else
import com.mojang.serialization.Dynamic;
//#endif
//#if MC < 26.3
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.dimension.DimensionType;
//#endif

public final class AvelWorldLoading {
    private static final String PLAYER_DIMENSION_TAG = "Dimension";

    public record JoiningDimension(ResourceLocation dimension, ResourceLocation effects) {
    }

    private AvelWorldLoading() {
    }

    public static JoiningDimension singleplayerJoiningDimension() {
        Minecraft minecraft = Minecraft.getInstance();
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (minecraft.level != null || server == null || !(minecraft.screen instanceof LevelLoadingScreen)) {
            return null;
        }
        //#if MC >= 26.3
        //$$ if (server.getPlayerList() == null) return null;
        //#endif
        ResourceKey<Level> dimension = savedPlayerDimension(savedPlayerTag(server));
        LevelStem stem = levelStem(server, dimension);
        if (stem == null) return null;
        return new JoiningDimension(dimension.location(), AvelDimensionEffects.of(stem.type().value()));
    }

    private static ResourceKey<Level> savedPlayerDimension(CompoundTag player) {
        if (player == null || !player.contains(PLAYER_DIMENSION_TAG)) return Level.OVERWORLD;
        //#if MC >= 26.3
        //$$ return Level.RESOURCE_KEY_CODEC.parse(NbtOps.INSTANCE, player.get(PLAYER_DIMENSION_TAG)).result().orElse(Level.OVERWORLD);
        //#else
        return DimensionType.parseLegacy(new Dynamic<>(NbtOps.INSTANCE, player.get(PLAYER_DIMENSION_TAG))).result().orElse(Level.OVERWORLD);
        //#endif
    }

//#if MC >= 26.3
    //$$ public static boolean isLoadingScreenShown() {
        //$$ return Minecraft.getInstance().screen instanceof LevelLoadingScreen;
    //$$ }
//$$
    //$$ private static CompoundTag savedPlayerTag(IntegratedServer server) {
        //$$ GameProfile profile = server.getSingleplayerProfile();
        //$$ return profile == null ? null : server.getPlayerList().loadPlayerData(new NameAndId(profile)).orElse(null);
    //$$ }
//$$
    //$$ private static LevelStem levelStem(IntegratedServer server, ResourceKey<Level> dimension) {
        //$$ return server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(dimension.location());
    //$$ }
//#else
    public static boolean isLoadingScreenShown() {
        Screen screen = Minecraft.getInstance().screen;
        return screen instanceof LevelLoadingScreen || screen instanceof ReceivingLevelScreen;
    }

    private static CompoundTag savedPlayerTag(IntegratedServer server) {
        return server.getWorldData().getLoadedPlayerTag();
    }

    private static LevelStem levelStem(IntegratedServer server, ResourceKey<Level> dimension) {
        return server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).get(dimension.location());
    }
//#endif
}
