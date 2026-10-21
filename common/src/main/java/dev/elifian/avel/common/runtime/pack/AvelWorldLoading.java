package dev.elifian.avel.common.runtime.pack;

//#if MC >= 26.3
//$$ import com.mojang.authlib.GameProfile;
//#else
import com.mojang.serialization.Dynamic;
//#endif
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
//#if MC < 26.3
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
//#endif
//#if MC < 26.3
import net.minecraft.client.gui.screens.Screen;
//#endif
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import net.minecraft.server.players.NameAndId;
//#endif
import net.minecraft.world.level.Level;
//#if MC < 26.3
import net.minecraft.world.level.dimension.DimensionType;
//#endif
import net.minecraft.world.level.dimension.LevelStem;

public final class AvelWorldLoading {
    private static final String PLAYER_DIMENSION_TAG = "Dimension";

    public record JoiningDimension(ResourceLocation dimension, ResourceLocation effects) {
    }

    private AvelWorldLoading() {
    }

    public static boolean isLoadingScreenShown() {
        //#if MC >= 26.3
        //$$ return Minecraft.getInstance().screen instanceof LevelLoadingScreen;
        //#else
        Screen screen = Minecraft.getInstance().screen;
        return screen instanceof LevelLoadingScreen || screen instanceof ReceivingLevelScreen;
        //#endif
    }

    public static JoiningDimension singleplayerJoiningDimension() {
        Minecraft minecraft = Minecraft.getInstance();
        IntegratedServer server = minecraft.getSingleplayerServer();
        //#if MC >= 26.3
        //$$ if (minecraft.level != null || server == null || !(minecraft.screen instanceof LevelLoadingScreen)) {
        //#else
        if (minecraft.level != null || server == null || !(minecraft.screen instanceof LevelLoadingScreen)) {
        //#endif
            return null;
        }
        //#if MC >= 26.3
        //$$ if (server.getPlayerList() == null) return null;
        //$$ ResourceKey<Level> dimension = savedPlayerDimension(savedPlayerTag(server));
        //$$ LevelStem stem = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(dimension.location());
        //#else
        ResourceKey<Level> dimension = savedPlayerDimension(server.getWorldData().getLoadedPlayerTag());
        LevelStem stem = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).get(dimension.location());
        //#endif
        if (stem == null) return null;
        return new JoiningDimension(dimension.location(), AvelDimensionEffects.of(stem.type().value()));
    }

    //#if MC >= 26.3
    //$$ private static CompoundTag savedPlayerTag(IntegratedServer server) {
        //$$ GameProfile profile = server.getSingleplayerProfile();
        //$$ return profile == null ? null : server.getPlayerList().loadPlayerData(new NameAndId(profile)).orElse(null);
    //$$ }
//$$
    //#endif
    private static ResourceKey<Level> savedPlayerDimension(CompoundTag player) {
        if (player == null || !player.contains(PLAYER_DIMENSION_TAG)) return Level.OVERWORLD;
        //#if MC >= 26.3
        //$$ return Level.RESOURCE_KEY_CODEC.parse(NbtOps.INSTANCE, player.get(PLAYER_DIMENSION_TAG)).result().orElse(Level.OVERWORLD);
        //#else
        return DimensionType.parseLegacy(new Dynamic<>(NbtOps.INSTANCE, player.get(PLAYER_DIMENSION_TAG))).result().orElse(Level.OVERWORLD);
        //#endif
    }
}
