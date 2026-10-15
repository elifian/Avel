package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.runtime.material.id.LumenDrawIds;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class LumenEntityMotion {
    private static final double STILL_DISTANCE_SQUARED = 1.0e-8;
    private static final int PRUNE_INTERVAL_FRAMES = 200;

    private final Reference2ObjectOpenHashMap<Entity, Track> tracks = new Reference2ObjectOpenHashMap<>();
    private long frame;

    public void beginFrame() {
        this.frame++;
        if (this.frame % PRUNE_INTERVAL_FRAMES == 0) {
            long previousFrame = this.frame - 1;
            this.tracks.values().removeIf(track -> track.frame < previousFrame);
        }
    }

    public void clear() {
        this.tracks.clear();
    }

    public void writeMotion(Entity entity, float partialTick, LumenDrawIds ids) {
        Track track = this.tracks.get(entity);
        if (track == null) {
            track = new Track();
            this.tracks.put(entity, track);
        }
        if (track.frame != this.frame) {
            double x = Mth.lerp(partialTick, entity.xOld, entity.getX());
            double y = Mth.lerp(partialTick, entity.yOld, entity.getY());
            double z = Mth.lerp(partialTick, entity.zOld, entity.getZ());
            boolean wasDrawnLastFrame = track.frame == this.frame - 1;
            track.motionX = wasDrawnLastFrame ? x - track.x : 0.0;
            track.motionY = wasDrawnLastFrame ? y - track.y : 0.0;
            track.motionZ = wasDrawnLastFrame ? z - track.z : 0.0;
            if (track.motionX * track.motionX + track.motionY * track.motionY + track.motionZ * track.motionZ
                    < STILL_DISTANCE_SQUARED) {
                track.motionX = 0.0;
                track.motionY = 0.0;
                track.motionZ = 0.0;
            }
            track.x = x;
            track.y = y;
            track.z = z;
            track.frame = this.frame;
        }
        ids.motionX = (float) track.motionX;
        ids.motionY = (float) track.motionY;
        ids.motionZ = (float) track.motionZ;
    }

    private static final class Track {
        long frame = Long.MIN_VALUE;
        double x;
        double y;
        double z;
        double motionX;
        double motionY;
        double motionZ;
    }
}
