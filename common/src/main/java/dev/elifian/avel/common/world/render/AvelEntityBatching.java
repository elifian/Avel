//#file-if MC < 26.3
package dev.elifian.avel.common.world.render;

import dev.elifian.avel.common.runtime.host.AvelWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

public final class AvelEntityBatching {
    private static final List<Entity> SORTED = new ArrayList<>();
    private static final Comparator<Entity> BY_TYPE = Comparator.comparingInt(entity -> BuiltInRegistries.ENTITY_TYPE.getId(entity.getType()));

    private static boolean isActive;

    private AvelEntityBatching() {
    }

    public static boolean isActive() {
        return isActive;
    }

    public static void begin() {
        isActive = AvelWorld.isActive();
    }

    public static void flush() {
        if (isActive && Minecraft.getInstance().renderBuffers().bufferSource() instanceof Batching batching) {
            batching.avel$flushBatchedTypes();
        }
    }

    public static void end() {
        flush();
        isActive = false;
        SORTED.clear();
    }

    public static Iterable<Entity> groupedByType(Iterable<Entity> entities) {
        if (!isActive) return entities;
        SORTED.clear();
        entities.forEach(SORTED::add);
        SORTED.sort(BY_TYPE);
        return SORTED;
    }

    public interface Batching {
        void avel$flushBatchedTypes();
    }
}
