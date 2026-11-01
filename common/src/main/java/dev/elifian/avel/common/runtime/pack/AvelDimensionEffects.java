package dev.elifian.avel.common.runtime.pack;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.DimensionType;

public final class AvelDimensionEffects {
    //#if MC >= 26.3
    //$$ private static final ResourceLocation OVERWORLD = ResourceLocation.withDefaultNamespace("overworld");
    //$$ private static final ResourceLocation THE_NETHER = ResourceLocation.withDefaultNamespace("the_nether");
    //$$ private static final ResourceLocation THE_END = ResourceLocation.withDefaultNamespace("the_end");
    //#endif

    private AvelDimensionEffects() {
    }

    public static ResourceLocation of(DimensionType type) {
        //#if MC >= 26.3
        //$$ return switch (type.skybox()) {
            //$$ case OVERWORLD -> OVERWORLD;
            //$$ case END -> THE_END;
            //$$ case NONE -> THE_NETHER;
        //$$ };
    //$$ }
//#else
    public static ResourceLocation of(DimensionType type) {
        return type.effectsLocation();
    }
//#endif
}
