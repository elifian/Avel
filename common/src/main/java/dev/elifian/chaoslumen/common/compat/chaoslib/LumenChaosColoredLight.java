package dev.elifian.chaoslumen.common.compat.chaoslib;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.shader.LumenInjectionProvider;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.shader.LumenVaryingType;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;

public final class LumenChaosColoredLight implements LumenInjectionProvider {
    private static final String CHAOSLIB_ID = "chaoslib";
    private static final String SHADER_FOLDER = "shaders/compat/chaoslib/colored_light/";
    private static final ResourceLocation CHAOSLIB_COLORED_LIGHT =
//#if MC >= 1.21.1
            ResourceLocation.withDefaultNamespace("shaders/include/chaos_colored_light.glsl");
//#else
            //$$ new ResourceLocation("shaders/include/chaos_colored_light.glsl");
//#endif
    private static final Set<LumenProgramFamily> LIT_FAMILIES = Set.of(LumenProgramFamily.TERRAIN,
            LumenProgramFamily.WATER, LumenProgramFamily.BLOCK, LumenProgramFamily.BLOCK_TRANSLUCENT,
            LumenProgramFamily.ENTITIES, LumenProgramFamily.ENTITIES_TRANSLUCENT);

    private final LumenShaderInjection blockLightTint;
    private final BooleanSupplier isColorVolumeSupported;

    LumenChaosColoredLight(LumenChaosColorVolume colorVolume, BooleanSupplier isColorVolumeSupported,
            BooleanSupplier hasDynamicLights) {
        this.blockLightTint = buildBlockLightTint(colorVolume, new LumenChaosHeldLight(), hasDynamicLights);
        this.isColorVolumeSupported = isColorVolumeSupported;
    }

    public static void register(LumenApi api) {
        LumenChaosColoredLight coloredLight = new LumenChaosColoredLight(new LumenChaosColorVolume(),
                LumenChaosColorVolume::isSupported, () -> api.lights().count() > 0);
        api.registerUniformProvider(coloredLight.blockLightTint.uniformProvider());
        api.registerInjectionProvider(coloredLight);
        LumenRuntimeManager.get().lights().addFrameRefresh(new LumenChaosMovedLights());
    }

    @Override
    public String id() {
        return CHAOSLIB_ID;
    }

    @Override
    public Set<LumenProgramFamily> families() {
        return LIT_FAMILIES;
    }

    @Override
    public LumenShaderInjection injection(LumenProgramFamily family, boolean isShadowPass) {
        boolean shouldTint = !isShadowPass && LIT_FAMILIES.contains(family)
                && this.isColorVolumeSupported.getAsBoolean();
        return shouldTint ? this.blockLightTint : LumenShaderInjection.none();
    }

    private static LumenShaderInjection buildBlockLightTint(LumenChaosColorVolume colorVolume,
            LumenChaosHeldLight heldLight, BooleanSupplier hasDynamicLights) {
        return LumenShaderInjection.builder(CHAOSLIB_ID)
                .beforeUniformUpdate(() -> refreshLightSources(colorVolume, heldLight))
                .activeWhile(() -> colorVolume.hasColorVoxels() || heldLight.isLit()
                        || hasDynamicLights.getAsBoolean())
                .uniformVec3("ColorVolumeCamera", colorVolume::cameraOffset)
                .uniformVec3("ColorVolumeSize", colorVolume::size)
                .uniformVec3("ColorVolumeOrigin", colorVolume::origin)
                .samplerBuffer("ColorVolume", colorVolume::textureId)
                .uniformFloat("SkyBrightness", LumenChaosColoredLight::skyBrightness)
                .uniformInt("HasColorVoxels", colorVolume::hasColorVoxelsFlag)
                .uniformVec4("HeldLightMainHand", heldLight::mainHand)
                .uniformVec4("HeldLightOffHand", heldLight::offHand)
                .varying("chaoslib_position", LumenVaryingType.VEC3)
                .varying("chaoslib_lightmapCoord", LumenVaryingType.VEC2)
                .varying("chaoslib_heldLightTint", LumenVaryingType.VEC3)
                .declarations(CHAOSLIB_COLORED_LIGHT)
                .declarations(shaderFile("declarations.glsl"))
                .hook(LumenShaderHook.VERTEX_BEFORE, shaderFile("vertex_before.glsl"))
                .hook(LumenShaderHook.FRAGMENT_AFTER, shaderFile("fragment_after.glsl"))
                .build();
    }

    private static float skyBrightness() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 1.0f : level.getSkyDarken(1.0f);
    }

    private static void refreshLightSources(LumenChaosColorVolume colorVolume, LumenChaosHeldLight heldLight) {
        colorVolume.refresh();
        heldLight.refresh();
    }

    private static ResourceLocation shaderFile(String name) {
        return ChaosLumen.id(SHADER_FOLDER + name);
    }
}
