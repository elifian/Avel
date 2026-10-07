package dev.elifian.chaoslumen.common.api.control;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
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
 * Where an override applies, judged once per frame from the camera: a dimension, a biome or biome tag, a box of the
 * world, the fluid the camera is in, or any combination. Overrides set through
 * {@link LumenSceneControl#within(LumenScope)} or {@link LumenElementControl#within(LumenScope)} only take effect while
 * their scope matches; outside it they behave as if they were not set, revealing the value below. Each scope of an
 * owner is a separate override, so one mod can give every dimension or biome its own fog.
 *
 * <p>A scope's weight rises to 1 while it matches and falls to 0 while it does not, over
 * {@link #transitionMillis()} (immediately by default), and multiplies the override's own fade weight: numeric scene
 * values blend smoothly across a biome border with {@code LumenScope.biome(tag).blending(Duration.ofSeconds(3))}.
 * Mods may implement their own scopes (a boss arena, a ritual); {@link #matches} then runs on the render thread once
 * per frame and override identity uses {@code equals}.</p>
 */
public interface LumenScope {
    /** Scope that always matches: plain overrides use it. */
    LumenScope EVERYWHERE = new Everywhere();

    /** Whether the scope applies for the frame seen from {@code camera}. */
    boolean matches(Camera camera);

    /** Short readable description for the player's override list, e.g. {@code dimension twilightforest:twilight_forest}. */
    String describe();

    /** Time in milliseconds the scope weight takes to move between 0 and 1; {@code 0} switches immediately. */
    default long transitionMillis() {
        return 0L;
    }

    /** Same scope, faded in and out over {@code transition} when the camera enters or leaves it. */
    default LumenScope blending(Duration transition) {
        return new Blending(this, transition.toMillis());
    }

    /** Scope matching only where both this and {@code other} match. */
    default LumenScope and(LumenScope other) {
        return new All(List.of(this, other));
    }

    /** Matches while the camera is in {@code dimension}. */
    static LumenScope dimension(ResourceKey<Level> dimension) {
        return new InDimension(dimension);
    }

    /** Matches while the camera is in biome {@code biome}. */
    static LumenScope biome(ResourceKey<Biome> biome) {
        return new InBiome(biome);
    }

    /** Matches while the camera's biome is in {@code tag}. */
    static LumenScope biomeTag(TagKey<Biome> tag) {
        return new InBiomeTag(tag);
    }

    /** Matches while the camera is inside {@code box} (world coordinates), in any dimension; combine with {@link #and}. */
    static LumenScope region(AABB box) {
        return new InRegion(box);
    }

    /** Matches while the camera is submerged in a fluid of vanilla fog type {@code fogType} (water, lava, powder snow). */
    static LumenScope cameraFluid(FogType fogType) {
        return new InFogType(fogType);
    }

    /** Matches while the camera is below the surface of a fluid in {@code tag}, modded fluids included. */
    static LumenScope cameraFluid(TagKey<Fluid> tag) {
        return new InFluidTag(tag);
    }

    /** What a {@link LumenScope} can see of the frame. */
    interface Camera {
        /** Dimension of the client level. */
        ResourceKey<Level> dimension();

        /** Biome at the camera position. */
        Holder<Biome> biome();

        /** Camera position in world coordinates. */
        Vec3 position();

        /** Vanilla fog type of the medium the camera is in ({@link FogType#NONE} in air). */
        FogType fogType();

        /** Fluid the camera is submerged in (below its surface), or the empty fluid state. */
        FluidState fluid();
    }

    /** {@link #EVERYWHERE}. */
    record Everywhere() implements LumenScope {
        @Override
        public boolean matches(Camera camera) {
            return true;
        }

        @Override
        public String describe() {
            return "everywhere";
        }
    }

    /** {@link #dimension(ResourceKey)}. */
    record InDimension(ResourceKey<Level> dimension) implements LumenScope {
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

    /** {@link #biome(ResourceKey)}. */
    record InBiome(ResourceKey<Biome> biome) implements LumenScope {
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

    /** {@link #biomeTag(TagKey)}. */
    record InBiomeTag(TagKey<Biome> tag) implements LumenScope {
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

    /** {@link #region(AABB)}. */
    record InRegion(AABB box) implements LumenScope {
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

    /** {@link #cameraFluid(FogType)}. */
    record InFogType(FogType fogType) implements LumenScope {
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

    /** {@link #cameraFluid(TagKey)}. */
    record InFluidTag(TagKey<Fluid> tag) implements LumenScope {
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

    /** {@link #and(LumenScope)}. */
    record All(List<LumenScope> scopes) implements LumenScope {
        public All {
            scopes = List.copyOf(scopes);
        }

        @Override
        public boolean matches(Camera camera) {
            for (LumenScope scope : this.scopes) {
                if (!scope.matches(camera)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public String describe() {
            StringBuilder description = new StringBuilder();
            for (LumenScope scope : this.scopes) {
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
            for (LumenScope scope : this.scopes) {
                longest = Math.max(longest, scope.transitionMillis());
            }
            return longest;
        }
    }

    /** {@link #blending(Duration)}. */
    record Blending(LumenScope scope, long transitionMillis) implements LumenScope {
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
