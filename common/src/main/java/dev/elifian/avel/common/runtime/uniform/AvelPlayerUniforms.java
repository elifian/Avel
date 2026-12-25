package dev.elifian.avel.common.runtime.uniform;

import dev.elifian.avel.common.config.AvelColorProfile;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.override.AvelScopeCamera;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorCorrection;
import dev.elifian.avel.common.runtime.feature.comfort.AvelComfortFilter;
import dev.elifian.avel.common.runtime.material.AvelMaterialRegistryImpl;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.FogType;

final class AvelPlayerUniforms {
    private static final int EYE_IN_AIR = 0;
    private static final int EYE_IN_WATER = 1;
    private static final int EYE_IN_LAVA = 2;
    private static final int EYE_IN_POWDER_SNOW = 3;
    private static final float UNAVAILABLE_VITAL = -1.0f;
    private static final float MAX_HUNGER = 20.0f;
    private static final float MAX_ARMOR = 50.0f;

    private AvelPlayerUniforms() {
    }

    static void write(AvelFrameWriter frame, Minecraft minecraft, Camera camera, ClientLevel level) {
        LocalPlayer player = minecraft.player;
        frame.integer("isEyeInWater", eyeInFluidId(level, camera));
        writeSettings(frame, minecraft);
        if (isSurvivalPlayer(minecraft, player)) writeVitals(frame, player);
        else writeUnavailableVitals(frame);
        writeStatus(frame, player);
        frame.vec3("heldBlockLightColor", 1.0f, 1.0f, 1.0f);
        frame.vec3("heldBlockLightColor2", 1.0f, 1.0f, 1.0f);
        float mood = minecraft.getCameraEntity() instanceof LocalPlayer cameraPlayer ? Mth.clamp(cameraPlayer.getCurrentMood(), 0.0f, 1.0f) : 0.0f;
        frame.scalar("playerMood", mood);
        frame.scalar("constantMood", mood);
    }

    private static int eyeInFluidId(ClientLevel level, Camera camera) {
        int vanillaId = eyeInFluidId(camera.getFluidInCamera());
        if (vanillaId != EYE_IN_AIR || level == null) return vanillaId;
        return eyeInReferencedFluidId(level, camera);
    }

    private static int eyeInFluidId(FogType fluid) {
        return switch (fluid) {
            case WATER -> EYE_IN_WATER;
            case LAVA -> EYE_IN_LAVA;
            case POWDER_SNOW -> EYE_IN_POWDER_SNOW;
            default -> EYE_IN_AIR;
        };
    }

    private static int eyeInReferencedFluidId(Level level, Camera camera) {
        AvelMaterialRegistryImpl materials = AvelRuntimeManager.get().materials();
        if (!materials.hasFluidReferences()) return EYE_IN_AIR;
        //#if MC >= 26.3
        //$$ Fluid submerging = AvelScopeCamera.submergingFluid(level, camera.getPosition()).getType();
        //#else
        Fluid submerging = AvelScopeCamera.submergingFluid(level, camera.getPosition()).getType();
        //#endif
        Fluid family = materials.fluidFamily(submerging);
        if (family == submerging) return EYE_IN_AIR;
        if (family.isSame(Fluids.WATER)) return EYE_IN_WATER;
        return family.isSame(Fluids.LAVA) ? EYE_IN_LAVA : EYE_IN_AIR;
    }

    private static void writeSettings(AvelFrameWriter frame, Minecraft minecraft) {
        Options options = minecraft.options;
        boolean isSpectator = minecraft.gameMode != null && minecraft.gameMode.getPlayerMode() == GameType.SPECTATOR;
        //#if MC >= 26.3
        //$$ frame.flag("hideGUI", minecraft.options.hideGui);
        //#else
        frame.flag("hideGUI", options.hideGui);
        //#endif
        frame.flag("isRightHanded", options.mainHand().get() == HumanoidArm.RIGHT);
        frame.flag("firstPersonCamera", options.getCameraType().isFirstPerson());
        frame.flag("isSpectator", isSpectator);
        frame.scalar("screenBrightness", options.gamma().get().floatValue());
        frame.scalar("avelScreenEffectScale", options.screenEffectScale().get().floatValue());
        frame.scalar("avelFovEffectScale", options.fovEffectScale().get().floatValue());
        writeAccessibility(frame);
    }

    private static void writeAccessibility(AvelFrameWriter frame) {
        AvelColorProfile colorBlindness = AvelColorCorrection.get().savedProfile();
        frame.integer("avelColorBlindness", colorBlindness.dominant().ordinal());
        frame.scalar("avelColorBlindnessSeverity", colorBlindness.dominantSeverity());
        frame.scalar("avelColorBlindnessRedGreen", colorBlindness.redGreen());
        frame.scalar("avelColorBlindnessBlueYellow", colorBlindness.blueYellow());
        frame.flag("avelColorCorrection", colorBlindness.corrects());
        frame.flag("avelFlashProtection", AvelRuntimeManager.get().setting(AvelConfig.FLASH_PROTECTION));
        frame.scalar("avelBrightnessLimit", AvelComfortFilter.brightnessLimit());
    }

    private static boolean isSurvivalPlayer(Minecraft minecraft, LocalPlayer player) {
        return player != null && minecraft.gameMode != null && minecraft.gameMode.getPlayerMode().isSurvival();
    }

    private static void writeVitals(AvelFrameWriter frame, LocalPlayer player) {
        frame.scalar("currentPlayerHealth", player.getHealth() / player.getMaxHealth());
        frame.scalar("maxPlayerHealth", player.getMaxHealth());
        frame.scalar("currentPlayerHunger", player.getFoodData().getFoodLevel() / MAX_HUNGER);
        frame.scalar("maxPlayerHunger", MAX_HUNGER);
        frame.scalar("currentPlayerAir", (float) player.getAirSupply() / (float) player.getMaxAirSupply());
        frame.scalar("maxPlayerAir", player.getMaxAirSupply());
        frame.scalar("currentPlayerArmor", player.getArmorValue() / MAX_ARMOR);
        frame.scalar("maxPlayerArmor", MAX_ARMOR);
    }

    private static void writeUnavailableVitals(AvelFrameWriter frame) {
        frame.scalar("currentPlayerHealth", UNAVAILABLE_VITAL);
        frame.scalar("maxPlayerHealth", UNAVAILABLE_VITAL);
        frame.scalar("currentPlayerHunger", UNAVAILABLE_VITAL);
        frame.scalar("maxPlayerHunger", UNAVAILABLE_VITAL);
        frame.scalar("currentPlayerAir", UNAVAILABLE_VITAL);
        frame.scalar("maxPlayerAir", UNAVAILABLE_VITAL);
        frame.scalar("currentPlayerArmor", UNAVAILABLE_VITAL);
        frame.scalar("maxPlayerArmor", UNAVAILABLE_VITAL);
    }

    private static void writeStatus(AvelFrameWriter frame, LocalPlayer player) {
        boolean hasPlayer = player != null;
        boolean isBurning = hasPlayer && player.isOnFire();
        boolean isHurt = hasPlayer && player.hurtTime > 0;
        boolean isOnGround = hasPlayer && player.onGround();
        frame.flag("isSleeping", hasPlayer && player.isSleeping());
        frame.flag("isHurt", isHurt);
        frame.flag("isInvisible", hasPlayer && player.isInvisible());
        frame.flag("isBurning", isBurning);
        frame.flag("isOnGround", isOnGround);
        writeOptiFineHardcodedStatus(frame, player, isBurning, isHurt, isOnGround);
    }

    private static void writeOptiFineHardcodedStatus(AvelFrameWriter frame, LocalPlayer player, boolean isBurning, boolean isHurt, boolean isOnGround) {
        frame.flag("is_burning", isBurning);
        frame.flag("is_hurt", isHurt);
        frame.flag("is_on_ground", isOnGround);
        frame.flag("is_sneaking", player != null && player.isCrouching());
        frame.flag("is_alive", player != null && player.isAlive());
        frame.flag("is_sprinting", player != null && player.isSprinting());
    }
}
