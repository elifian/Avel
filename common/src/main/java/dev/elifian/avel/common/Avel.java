package dev.elifian.avel.common;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Avel {
    public static final String MOD_ID = "avel";
    public static final Logger LOGGER = LoggerFactory.getLogger("Avel");

    private Avel() {
    }

    public static ResourceLocation id(String path) {
        return id(MOD_ID, path);
    }

    public static ResourceLocation id(String namespace, String path) {
//#if MC >= 1.21.1
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
//#else
        //$$ return new ResourceLocation(namespace, path);
//#endif
    }
}
