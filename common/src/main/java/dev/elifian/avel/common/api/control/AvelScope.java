package dev.elifian.avel.common.api.control;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Limits an override by dimension, biome, region, or camera fluid. Scope weight multiplies the override fade, and
 * custom scopes need stable equality.
 */
@ChaosApi.Since("0.1.0")
public interface AvelScope {
    /** Scope that always matches: plain overrides use it. */
    AvelScope EVERYWHERE = new Everywhere();

    boolean matches(Camera camera);

    /** Short description shown in the player's override list. */
    String describe();

    /** Milliseconds needed to move the scope weight between zero and one. */
    default long transitionMillis() {
        return 0L;
    }

    default AvelScope blending(Duration transition) {
        return new Blending(this, transition.toMillis());
    }

    default AvelScope and(AvelScope other) {
        return new All(List.of(this, other));
    }

    static AvelScope dimension(ResourceKey<Level> dimension) {
        return new InDimension(dimension);
    }

    static AvelScope biome(ResourceKey<Biome> biome) {
        return new InBiome(biome);
    }

    static AvelScope biomeTag(TagKey<Biome> tag) {
        return new InBiomeTag(tag);
    }

    /** Matches a world-space box in any dimension. Combine it with dimension() when needed. */
    static AvelScope region(AABB box) {
        return new InRegion(box);
    }

    /** Matches while the camera is submerged in a fluid of vanilla fog type fogType (water, lava, powder snow). */
    static AvelScope cameraFluid(FogType fogType) {
        return new InFogType(fogType);
    }

    /** Matches while the camera is below the surface of a fluid in tag, modded fluids included. */
    static AvelScope cameraFluid(TagKey<Fluid> tag) {
        return new InFluidTag(tag);
    }

    interface Camera {
        ResourceKey<Level> dimension();

        Holder<Biome> biome();

        Vec3 position();

        /** Vanilla fog type around the camera; NONE in air. */
        FogType fogType();

        /** Fluid the camera is submerged in (below its surface), or the empty fluid state. */
        FluidState fluid();
    }

    record Everywhere() implements AvelScope {
        @Override
        public boolean matches(Camera camera) {
            return true;
        }

        @Override
        public String describe() {
            return "everywhere";
        }
    }

    record InDimension(ResourceKey<Level> dimension) implements AvelScope {
        public InDimension {
            Objects.requireNonNull(dimension, "dimension");
        }

        @Override
        public boolean matches(Camera camera) {
            return this.dimension.equals(camera.dimension());
        }

        @Override
        public String describe() {
            return "dimension " + this.dimension.location();
        }
    }

    record InBiome(ResourceKey<Biome> biome) implements AvelScope {
        public InBiome {
            Objects.requireNonNull(biome, "biome");
        }

        @Override
        public boolean matches(Camera camera) {
            Holder<Biome> current = camera.biome();
            return current != null && current.is(this.biome);
        }

        @Override
        public String describe() {
            return "biome " + this.biome.location();
        }
    }

    record InBiomeTag(TagKey<Biome> tag) implements AvelScope {
        public InBiomeTag {
            Objects.requireNonNull(tag, "tag");
        }

        @Override
        public boolean matches(Camera camera) {
            Holder<Biome> current = camera.biome();
            return current != null && current.is(this.tag);
        }

        @Override
        public String describe() {
            return "biome #" + this.tag.location();
        }
    }

    record InRegion(AABB box) implements AvelScope {
        public InRegion {
            Objects.requireNonNull(box, "box");
        }

        @Override
        public boolean matches(Camera camera) {
            return this.box.contains(camera.position());
        }

        @Override
        public String describe() {
            return "region " + this.box;
        }
    }

    record InFogType(FogType fogType) implements AvelScope {
        public InFogType {
            Objects.requireNonNull(fogType, "fogType");
        }

        @Override
        public boolean matches(Camera camera) {
            return camera.fogType() == this.fogType;
        }

        @Override
        public String describe() {
            return "camera in " + this.fogType;
        }
    }

    record InFluidTag(TagKey<Fluid> tag) implements AvelScope {
        public InFluidTag {
            Objects.requireNonNull(tag, "tag");
        }

        @Override
        public boolean matches(Camera camera) {
            return camera.fluid().is(this.tag);
        }

        @Override
        public String describe() {
            return "camera in #" + this.tag.location();
        }
    }

    record All(List<AvelScope> scopes) implements AvelScope {
        public All {
            scopes = List.copyOf(scopes);
        }

        @Override
        public boolean matches(Camera camera) {
            for (AvelScope scope : this.scopes) {
                if (!scope.matches(camera)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public String describe() {
            StringBuilder description = new StringBuilder();
            for (AvelScope scope : this.scopes) {
                if (!description.isEmpty()) {
                    description.append(" and ");
                }
                description.append(scope.describe());
            }
            return description.toString();
        }

        @Override
        public long transitionMillis() {
            long longest = 0L;
            for (AvelScope scope : this.scopes) {
                longest = Math.max(longest, scope.transitionMillis());
            }
            return longest;
        }
    }

    record Blending(AvelScope scope, long transitionMillis) implements AvelScope {
        public Blending {
            Objects.requireNonNull(scope, "scope");
            if (transitionMillis < 0) {
                throw new IllegalArgumentException("Scope transition must not be negative");
            }
        }

        @Override
        public boolean matches(Camera camera) {
            return this.scope.matches(camera);
        }

        @Override
        public String describe() {
            return this.scope.describe();
        }
    }
}
