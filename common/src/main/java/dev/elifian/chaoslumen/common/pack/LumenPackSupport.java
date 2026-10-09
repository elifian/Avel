package dev.elifian.chaoslumen.common.pack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class LumenPackSupport {
    public static final String DIRECTORY = "shaderpacks";
    public static final String COMPAT_FILE = "compat.json";
    public static final String LANG_DIRECTORY = "lang";

    private LumenPackSupport() {
    }

    public static String folder(String packFileName) {
        return DIRECTORY + "/" + LumenPackKey.of(packFileName);
    }

    public static List<Resource> filesInResourcePackOrder(String packFileName, String relativePath) {
        String folder = folder(packFileName);
        String path = folder + "/" + relativePath;
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        List<Resource> files = new ArrayList<>();
        resources.listResourceStacks(folder, location -> location.getPath().equals(path))
                .values().forEach(files::addAll);
        if (files.size() > 1) {
            List<PackResources> resourcePackOrder = resources.listPacks().toList();
            files.sort(Comparator.comparingInt(resource -> resourcePackOrder.indexOf(resource.source())));
        }
        return files;
    }
}
