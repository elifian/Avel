package dev.elifian.chaoslumen.common.pack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class LumenResourceOverlays {
    private LumenResourceOverlays() {
    }

    public static List<Resource> inResourcePackOrder(String directory, String path) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        List<Resource> overlays = new ArrayList<>();
        resources.listResourceStacks(directory, location -> location.getPath().equals(path))
                .values().forEach(overlays::addAll);
        if (overlays.size() > 1) {
            List<PackResources> resourcePackOrder = resources.listPacks().toList();
            overlays.sort(Comparator.comparingInt(resource -> resourcePackOrder.indexOf(resource.source())));
        }
        return overlays;
    }
}
