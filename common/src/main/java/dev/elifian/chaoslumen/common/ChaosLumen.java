package dev.elifian.chaoslumen.common;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ChaosLumen {
    public static final String MOD_ID = "chaoslumen";
    public static final Logger LOGGER = LoggerFactory.getLogger("ChaosLumen");

    private ChaosLumen() {
    }

    public static ResourceLocation id(String path) {
//#if MC >= 1.21.1
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
//#else
        //$$ return new ResourceLocation(MOD_ID, path);
//#endif
    }
}
