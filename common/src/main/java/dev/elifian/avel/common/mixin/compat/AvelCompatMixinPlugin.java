package dev.elifian.avel.common.mixin.compat;

import dev.elifian.avel.common.compat.distanthorizons.AvelDistantHorizons;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

public final class AvelCompatMixinPlugin implements IMixinConfigPlugin {
    private static final String COMPAT_PACKAGE_SEGMENT = ".mixin.compat.";
    private static final char PACKAGE_SEPARATOR = '.';
    private static final char INTERNAL_NAME_SEPARATOR = '/';
    private static final String CATNIP_SUPER_BYTE_BUFFER = "net.createmod.catnip.render.ShadeSeparatingSuperByteBuffer";
    private static final String CHAOSLIB_ENGINE = "dev.elifian.chaoslib.common.engine.ChaosEngine";
    private static final String FABRIC_INDIGO_BLOCK_RENDER_CONTEXT = "net.fabricmc.fabric.impl.client.indigo.renderer.render.AbstractBlockRenderContext";
    private static final String FIGURA_AVATAR = "org.figuramc.figura.avatar.Avatar";
    private static final String FLYWHEEL_LIB_LINK = "dev.engine_room.flywheel.impl.FlwLibLinkImpl";
    private static final String HIGH_SEAS_IRIS_COMPAT = "com.maxenonyme.highseas.client.IrisCompat";
    private static final String SABLE_SINGLE_BLOCK_RENDER_DATA = "dev.ryanhcode.sable.sublevel.render.vanilla.VanillaSingleSubLevelRenderData";
    private static final String VEIL_FRAMEBUFFER_STACK = "foundry.veil.api.client.render.framebuffer.FramebufferStack";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String module = compatModuleOf(mixinClassName);
        return module == null || isAnyMarkerClassPresent(module);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    private static String compatModuleOf(String mixinClassName) {
        int segmentStart = mixinClassName.indexOf(COMPAT_PACKAGE_SEGMENT);
        if (segmentStart < 0) return null;
        int moduleStart = segmentStart + COMPAT_PACKAGE_SEGMENT.length();
        int moduleEnd = mixinClassName.indexOf(PACKAGE_SEPARATOR, moduleStart);
        if (moduleEnd < 0) return null;
        return mixinClassName.substring(moduleStart, moduleEnd);
    }

    private static boolean isAnyMarkerClassPresent(String module) {
        for (String markerClass : MARKER_CLASSES_BY_MODULE.getOrDefault(module, List.of())) {
            if (isClassPresent(markerClass)) return true;
        }
        return false;
    }

    private static boolean isClassPresent(String className) {
        try {
            String internalName = className.replace(PACKAGE_SEPARATOR, INTERNAL_NAME_SEPARATOR);
            MixinService.getService().getBytecodeProvider().getClassNode(internalName);
            return true;
        } catch (Exception exception) {
            return false;
        }
    }

//#if MC >= 1.21.1
    private static final String SODIUM_08_WORLD_RENDERER = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer";
    private static final String LODESTONE_WORLD_VFX_BUILDER = "team.lodestar.lodestone.systems.rendering.VFXBuilders$WorldVFXBuilder";

    private static final Map<String, List<String>> MARKER_CLASSES_BY_MODULE = Map.ofEntries(Map.entry("sodium", List.of(SODIUM_08_WORLD_RENDERER)), Map.entry("catnip", List.of(CATNIP_SUPER_BYTE_BUFFER)), Map.entry("chaoslib", List.of(CHAOSLIB_ENGINE)), Map.entry("distanthorizons", List.of(AvelDistantHorizons.API_CLASS)), Map.entry("figura", List.of(FIGURA_AVATAR)), Map.entry("flywheel", List.of(FLYWHEEL_LIB_LINK)), Map.entry("highseas", List.of(HIGH_SEAS_IRIS_COMPAT)), Map.entry("indigo", List.of(FABRIC_INDIGO_BLOCK_RENDER_CONTEXT)), Map.entry("lodestone", List.of(LODESTONE_WORLD_VFX_BUILDER)), Map.entry("sable", List.of(SABLE_SINGLE_BLOCK_RENDER_DATA)), Map.entry("veil", List.of(VEIL_FRAMEBUFFER_STACK)));
//#else
    //$$ private static final String SODIUM_05_OR_EMBEDDIUM_WORLD_RENDERER = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer";
    //$$ private static final String EMBEDDIUM_SHADER_MOD_BRIDGE = "org.embeddedt.embeddium.render.ShaderModBridge";
//$$
    //$$ private static final Map<String, List<String>> MARKER_CLASSES_BY_MODULE = Map.ofEntries(Map.entry("sodium", List.of(SODIUM_05_OR_EMBEDDIUM_WORLD_RENDERER)), Map.entry("embeddium", List.of(EMBEDDIUM_SHADER_MOD_BRIDGE)), Map.entry("catnip", List.of(CATNIP_SUPER_BYTE_BUFFER)), Map.entry("chaoslib", List.of(CHAOSLIB_ENGINE)), Map.entry("distanthorizons", List.of(AvelDistantHorizons.API_CLASS)), Map.entry("figura", List.of(FIGURA_AVATAR)), Map.entry("flywheel", List.of(FLYWHEEL_LIB_LINK)), Map.entry("highseas", List.of(HIGH_SEAS_IRIS_COMPAT)), Map.entry("indigo", List.of(FABRIC_INDIGO_BLOCK_RENDER_CONTEXT)), Map.entry("sable", List.of(SABLE_SINGLE_BLOCK_RENDER_DATA)), Map.entry("veil", List.of(VEIL_FRAMEBUFFER_STACK)));
//#endif
}
