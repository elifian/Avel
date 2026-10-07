package dev.elifian.chaoslumen.common.runtime.light;

import dev.elifian.chaoslumen.common.api.light.LumenLight;
import dev.elifian.chaoslumen.common.api.light.LumenLightHandle;
import dev.elifian.chaoslumen.common.api.light.LumenLights;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class LumenLightRegistry implements LumenLights {
    private final List<RegisteredLight> lights = new ArrayList<>();
    private final List<RegisteredLight> nearestLights = new ArrayList<>();
    private final Comparator<RegisteredLight> byCameraDistance =
            Comparator.comparingDouble(RegisteredLight::cameraDistanceSquared);

    @Override
    public LumenLightHandle add(String owner, LumenLight light) {
        return register(owner, null, light);
    }

    @Override
    public LumenLightHandle attach(String owner, Entity entity, LumenLight light) {
        return register(owner, Objects.requireNonNull(entity, "entity"), light);
    }

    @Override
    public void removeAll(String owner) {
        this.lights.removeIf(light -> {
            boolean isOwned = light.owner.equals(owner);
            if (isOwned) {
                light.isRemoved = true;
            }
            return isOwned;
        });
    }

    @Override
    public int count() {
        return this.lights.size();
    }

    public List<VisibleLight> nearestLights(Vec3 camera, float partialTick, int maxLights, List<VisibleLight> out) {
        out.clear();
        this.lights.removeIf(RegisteredLight::shouldBeDropped);
        List<RegisteredLight> candidates = this.nearestLights;
        candidates.clear();
        for (RegisteredLight light : this.lights) {
            light.locate(camera, partialTick);
            if (light.reachesCameraSurroundings()) {
                candidates.add(light);
            }
        }
        candidates.sort(this.byCameraDistance);
        int visibleCount = Math.min(maxLights, candidates.size());
        for (int i = 0; i < visibleCount; i++) {
            out.add(candidates.get(i).visibleLight());
        }
        return out;
    }

    private LumenLightHandle register(String owner, Entity entity, LumenLight light) {
        RegisteredLight registered = new RegisteredLight(Objects.requireNonNull(owner, "owner"), entity,
                Objects.requireNonNull(light, "light"));
        this.lights.add(registered);
        return registered;
    }

    public record VisibleLight(double relativeX, double relativeY, double relativeZ, LumenLight light) {
    }

    private final class RegisteredLight implements LumenLightHandle {
        private static final double SURROUNDINGS_DISTANCE = 256.0;

        private final String owner;
        private final Entity entity;
        private LumenLight light;
        private boolean isRemoved;
        private double relativeX;
        private double relativeY;
        private double relativeZ;

        RegisteredLight(String owner, Entity entity, LumenLight light) {
            this.owner = owner;
            this.entity = entity;
            this.light = light;
        }

        @Override
        public void update(LumenLight light) {
            this.light = Objects.requireNonNull(light, "light");
        }

        @Override
        public LumenLight light() {
            return this.light;
        }

        @Override
        public void remove() {
            if (!this.isRemoved) {
                this.isRemoved = true;
                LumenLightRegistry.this.lights.remove(this);
            }
        }

        @Override
        public boolean isAlive() {
            return !shouldBeDropped();
        }

        boolean shouldBeDropped() {
            return this.isRemoved || this.entity != null && this.entity.isRemoved();
        }

        void locate(Vec3 camera, float partialTick) {
            Vec3 offset = this.light.position();
            Vec3 anchor = this.entity == null ? Vec3.ZERO : this.entity.getPosition(partialTick);
            this.relativeX = anchor.x + offset.x - camera.x;
            this.relativeY = anchor.y + offset.y - camera.y;
            this.relativeZ = anchor.z + offset.z - camera.z;
        }

        boolean reachesCameraSurroundings() {
            double reach = SURROUNDINGS_DISTANCE + this.light.radius();
            return this.light.intensity() > 0.0f && cameraDistanceSquared() < reach * reach;
        }

        double cameraDistanceSquared() {
            return this.relativeX * this.relativeX + this.relativeY * this.relativeY + this.relativeZ * this.relativeZ;
        }

        VisibleLight visibleLight() {
            return new VisibleLight(this.relativeX, this.relativeY, this.relativeZ, this.light);
        }
    }
}
