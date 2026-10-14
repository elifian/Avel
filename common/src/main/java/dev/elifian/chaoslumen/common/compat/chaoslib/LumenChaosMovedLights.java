package dev.elifian.chaoslumen.common.compat.chaoslib;

import dev.elifian.chaoslib.common.api.render.ChaosRenderSpaces;
import dev.elifian.chaoslumen.common.api.light.LumenLight;
import dev.elifian.chaoslumen.common.api.light.LumenLightHandle;
import dev.elifian.chaoslumen.common.api.light.LumenLights;
import dev.elifian.chaoslumen.common.runtime.light.LumenLightRegistry;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

final class LumenChaosMovedLights implements LumenLightRegistry.FrameRefresh {
    private static final String OWNER = "chaoslib:moved_blocks";

    private final Long2ObjectOpenHashMap<LumenLightHandle> handles = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet seen = new LongOpenHashSet();

    @Override
    public void refresh(LumenLights lights, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        this.seen.clear();
        if (level != null) {
            ChaosRenderSpaces.forEachMovedLight(level, partialTick, (storedPos, state, x, y, z, lightLevel, rgb) -> {
                LumenLightHandle handle = this.handles.get(storedPos);
                if (handle == null || !handle.isAlive()) {
                    this.handles.put(storedPos, lights.add(OWNER, movedLight(x, y, z, rgb, lightLevel)));
                } else if (!isAt(handle.light(), x, y, z, rgb, lightLevel)) {
                    handle.update(movedLight(x, y, z, rgb, lightLevel));
                }
                this.seen.add(storedPos);
            });
        }
        for (ObjectIterator<Long2ObjectMap.Entry<LumenLightHandle>> iterator =
                this.handles.long2ObjectEntrySet().fastIterator(); iterator.hasNext(); ) {
            Long2ObjectMap.Entry<LumenLightHandle> entry = iterator.next();
            if (!this.seen.contains(entry.getLongKey())) {
                entry.getValue().remove();
                iterator.remove();
            }
        }
    }

    private static LumenLight movedLight(double x, double y, double z, int rgb, int lightLevel) {
        return LumenLight.ofLevel(new Vec3(x, y, z), rgb, lightLevel).occluded(true);
    }

    private static boolean isAt(LumenLight light, double x, double y, double z, int rgb, int lightLevel) {
        Vec3 position = light.position();
        float level = Math.max(0, Math.min(LumenLights.MAX_LIGHT_LEVEL, lightLevel));
        return position.x == x && position.y == y && position.z == z && light.color() == rgb
                && light.intensity() == level / LumenLights.MAX_LIGHT_LEVEL;
    }
}
