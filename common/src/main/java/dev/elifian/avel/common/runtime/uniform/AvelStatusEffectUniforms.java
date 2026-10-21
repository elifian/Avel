package dev.elifian.avel.common.runtime.uniform;

import dev.elifian.avel.common.api.control.AvelSceneValue;
import dev.elifian.avel.common.runtime.control.scene.AvelSceneControlImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

final class AvelStatusEffectUniforms {
    private static final float BLINDNESS_FADE_TICKS = 20.0f;
    private static final float DARKNESS_PULSE_SPEED = 0.025f;
    private static final float DARKNESS_PULSE_AMPLITUDE = 0.45f;

    private final AvelSceneControlImpl scene;

    AvelStatusEffectUniforms(AvelSceneControlImpl scene) {
        this.scene = scene;
    }

    void write(AvelFrameWriter frame, Minecraft minecraft, float partialTick) {
        LocalPlayer player = minecraft.player;
        LivingEntity viewer = minecraft.getCameraEntity() instanceof LivingEntity living ? living : null;
        float nightVision = nightVision(viewer, player, partialTick);
        float blindness = viewer == null ? 0.0f : blindness(viewer);
        frame.scalar("nightVision", this.scene.applyFloat(AvelSceneValue.NIGHT_VISION, nightVision));
        frame.scalar("blindness", this.scene.applyFloat(AvelSceneValue.BLINDNESS, blindness));
        frame.scalar("darknessFactor", viewer == null ? 0.0f : darknessFactor(viewer, partialTick));
        frame.scalar("darknessLightFactor", player == null ? 0.0f : darknessLightFactor(minecraft.options, player, partialTick));
    }

    private static float nightVision(LivingEntity viewer, LocalPlayer player, float partialTick) {
        float nightVision = 0.0f;
        if (viewer != null && viewer.hasEffect(MobEffects.NIGHT_VISION)) {
            //#if MC >= 26.3
            //$$ nightVision = Mth.clamp(GameRenderer.nightVisionScale(viewer, partialTick), 0.0f, 1.0f);
            //#else
            nightVision = Mth.clamp(GameRenderer.getNightVisionScale(viewer, partialTick), 0.0f, 1.0f);
            //#endif
        }
        boolean hasConduitVision = player != null && player.hasEffect(MobEffects.CONDUIT_POWER);
        if (nightVision <= 0.0f && hasConduitVision) nightVision = Mth.clamp(player.getWaterVision(), 0.0f, 1.0f);
        return nightVision;
    }

    private static float blindness(LivingEntity viewer) {
        MobEffectInstance blindness = viewer.getEffect(MobEffects.BLINDNESS);
        if (blindness == null) return 0.0f;
        if (blindness.isInfiniteDuration()) return 1.0f;
        return Mth.clamp(blindness.getDuration() / BLINDNESS_FADE_TICKS, 0.0f, 1.0f);
    }

    private static float darknessFactor(LivingEntity entity, float partialTick) {
        MobEffectInstance darkness = entity.getEffect(MobEffects.DARKNESS);
        if (darkness == null) return 0.0f;
        //#if MC >= 1.21.1
        return darkness.getBlendFactor(entity, partialTick);
        //#else
        //$$ return darkness.getFactorData().isPresent() ? darkness.getFactorData().get().getFactor(entity, partialTick) : 0.0f;
        //#endif
    }

    private static float darknessLightFactor(Options options, LocalPlayer player, float partialTick) {
        float effectScale = options.darknessEffectScale().get().floatValue();
        float scaledDarkness = darknessFactor(player, partialTick) * effectScale;
        float pulse = Mth.cos((player.tickCount - partialTick) * (float) Math.PI * DARKNESS_PULSE_SPEED) * DARKNESS_PULSE_AMPLITUDE * scaledDarkness;
        return Math.max(0.0f, pulse) * effectScale;
    }
}
