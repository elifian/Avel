package dev.elifian.avel.common.compat.chaoslib;

import dev.elifian.chaoslib.common.api.render.ChaosRenderSpaces;
import dev.elifian.avel.common.api.light.AvelLight;
import dev.elifian.avel.common.api.light.AvelLightHandle;
import dev.elifian.avel.common.api.light.AvelLights;
import dev.elifian.avel.common.runtime.light.AvelLightRegistry;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

final class AvelChaosMovedLights implements AvelLightRegistry.FrameRefresh {
    private static final String OWNER = "chaoslib:moved_blocks";

    private final Long2ObjectOpenHashMap<AvelLightHandle> handles = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet seen = new LongOpenHashSet();

    @Override
    public void refresh(AvelLights lights, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        this.seen.clear();
        if (level != null) {
            ChaosRenderSpaces.forEachMovedLight(level, partialTick, (storedPos, state, x, y, z, lightLevel, rgb) -> {
                AvelLightHandle handle = this.handles.get(storedPos);
                if (handle == null || !handle.isAlive()) {
                    this.handles.put(storedPos, lights.add(OWNER, movedLight(x, y, z, rgb, lightLevel)));
                } else if (!isAt(handle.light(), x, y, z, rgb, lightLevel)) {
                    handle.update(movedLight(x, y, z, rgb, lightLevel));
                }
                this.seen.add(storedPos);
            });
        }
        for (ObjectIterator<Long2ObjectMap.Entry<AvelLightHandle>> iterator =
                this.handles.long2ObjectEntrySet().fastIterator(); iterator.hasNext(); ) {
            Long2ObjectMap.Entry<AvelLightHandle> entry = iterator.next();
            if (!this.seen.contains(entry.getLongKey())) {
                entry.getValue().remove();
                iterator.remove();
            }
        }
    }

    private static AvelLight movedLight(double x, double y, double z, int rgb, int lightLevel) {
        return AvelLight.ofLevel(new Vec3(x, y, z), rgb, lightLevel).occluded(true);
    }

    private static boolean isAt(AvelLight light, double x, double y, double z, int rgb, int lightLevel) {
        Vec3 position = light.position();
        float level = Math.max(0, Math.min(AvelLights.MAX_LIGHT_LEVEL, lightLevel));
        return position.x == x && position.y == y && position.z == z && light.color() == rgb
                && light.intensity() == level / AvelLights.MAX_LIGHT_LEVEL;
    }
}
