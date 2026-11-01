package dev.elifian.avel.common.compat.chaoslib;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.AvelApi;
import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;

public final class AvelChaosColoredLight implements AvelInjectionProvider {
    private static final String CHAOSLIB_ID = "chaoslib";
    private static final String SHADER_FOLDER = "shaders/compat/chaoslib/colored_light/";
    private static final Set<AvelProgramFamily> LIT_FAMILIES = Set.of(AvelProgramFamily.TERRAIN, AvelProgramFamily.WATER, AvelProgramFamily.BLOCK, AvelProgramFamily.BLOCK_TRANSLUCENT, AvelProgramFamily.ENTITIES, AvelProgramFamily.ENTITIES_TRANSLUCENT);

    private final AvelShaderInjection blockLightTint;
    private final BooleanSupplier isColorVolumeSupported;

    AvelChaosColoredLight(AvelChaosColorVolume colorVolume, BooleanSupplier isColorVolumeSupported, BooleanSupplier hasDynamicLights) {
        this.blockLightTint = buildBlockLightTint(colorVolume, new AvelChaosHeldLight(), hasDynamicLights);
        this.isColorVolumeSupported = isColorVolumeSupported;
    }

    public static void register(AvelApi api) {
        AvelChaosColoredLight coloredLight = new AvelChaosColoredLight(new AvelChaosColorVolume(), AvelChaosColorVolume::isSupported,
                () -> api.lights().count() > 0);
        api.registerUniformProvider(coloredLight.blockLightTint.uniformProvider());
        api.registerInjectionProvider(coloredLight);
        AvelRuntimeManager.get().lights().addFrameRefresh(new AvelChaosMovedLights());
    }

    @Override
    public String id() {
        return CHAOSLIB_ID;
    }

    @Override
    public Set<AvelProgramFamily> families() {
        return LIT_FAMILIES;
    }

    @Override
    public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
        boolean shouldTint = !isShadowPass && LIT_FAMILIES.contains(family) && this.isColorVolumeSupported.getAsBoolean();
        return shouldTint ? this.blockLightTint : AvelShaderInjection.none();
    }

    private static AvelShaderInjection buildBlockLightTint(AvelChaosColorVolume colorVolume, AvelChaosHeldLight heldLight, BooleanSupplier hasDynamicLights) {
        AvelShaderInjection.Builder builder = AvelShaderInjection.builder(CHAOSLIB_ID)
                .beforeUniformUpdate(() -> refreshLightSources(colorVolume, heldLight))
                .activeWhile(() -> colorVolume.hasColorVoxels() || heldLight.isLit() || hasDynamicLights.getAsBoolean())
                .uniformVec3("ColorVolumeCamera", colorVolume::cameraOffset)
                .uniformVec3("ColorVolumeSize", colorVolume::size)
                .uniformVec3("ColorVolumeOrigin", colorVolume::origin);
        bindColorVolume(builder, colorVolume);
        return builder
                .uniformFloat("SkyBrightness", AvelChaosColoredLight::skyBrightness)
                .uniformInt("HasColorVoxels", colorVolume::hasColorVoxelsFlag)
                .uniformVec4("HeldLightMainHand", heldLight::mainHand)
                .uniformVec4("HeldLightOffHand", heldLight::offHand)
                .varying("chaoslib_position", AvelVaryingType.VEC3)
                .varying("chaoslib_lightmapCoord", AvelVaryingType.VEC2)
                .varying("chaoslib_heldLightTint", AvelVaryingType.VEC3)
                .declarations(CHAOSLIB_COLORED_LIGHT)
                .declarations(shaderFile("declarations.glsl"))
                .hook(AvelShaderHook.VERTEX_BEFORE, shaderFile("vertex_before.glsl"))
                .hook(AvelShaderHook.FRAGMENT_AFTER, shaderFile("fragment_after.glsl"))
                .build();
    }

    private static void bindColorVolume(AvelShaderInjection.Builder builder, AvelChaosColorVolume colorVolume) {
//#if MC >= 26.3
        //$$ builder.samplerBuffer("ColorVolume", colorVolume::texture);
//#else
        builder.samplerBuffer("ColorVolume", colorVolume::textureId);
//#endif
    }

    private static float skyBrightness() {
        ClientLevel level = Minecraft.getInstance().level;
//#if MC >= 26.3
        //$$ return level == null ? 1.0f : Minecraft.getInstance().gameRenderer.gameRenderState().lightmapRenderState.skyFactor;
//#else
        return level == null ? 1.0f : level.getSkyDarken(1.0f);
//#endif
    }

    private static void refreshLightSources(AvelChaosColorVolume colorVolume, AvelChaosHeldLight heldLight) {
        colorVolume.refresh();
        heldLight.refresh();
    }

    private static ResourceLocation shaderFile(String name) {
        return Avel.id(SHADER_FOLDER + name);
    }

//#if MC >= 1.21.1
    private static final ResourceLocation CHAOSLIB_COLORED_LIGHT = ResourceLocation.withDefaultNamespace("shaders/include/chaos_colored_light.glsl");
//#else
    //$$ private static final ResourceLocation CHAOSLIB_COLORED_LIGHT = new ResourceLocation("shaders/include/chaos_colored_light.glsl");
//#endif
}
