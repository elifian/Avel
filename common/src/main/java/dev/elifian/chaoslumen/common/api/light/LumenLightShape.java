package dev.elifian.chaoslumen.common.api.light;

import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Where a LumenLight shines: equally in every direction from a point, in a cone, or from the surface of an
 * axis-aligned box (a glowing panel, a lava lake, a lit window). The light's radius is measured from that point, cone
 * apex or box surface.
 */
@ChaosApi.Since("0.1.0")
public sealed interface LumenLightShape permits LumenLightShape.Point, LumenLightShape.Spot, LumenLightShape.Box {
    LumenLightShape POINT = new Point();

    /**
     * A cone around direction (world space, normalised here). Light is full inside innerAngleDegrees from the axis
     * and fades to nothing at outerAngleDegrees; both are half-angles in 0..180.
     */
    static Spot spot(Vector3fc direction, float innerAngleDegrees, float outerAngleDegrees) {
        return new Spot(direction, innerAngleDegrees, outerAngleDegrees);
    }

    /** A box around the light's position with the given half sizes in blocks along x, y and z. */
    static Box box(float halfX, float halfY, float halfZ) {
        return new Box(halfX, halfY, halfZ);
    }

    record Point() implements LumenLightShape {
    }

    record Spot(Vector3fc direction, float innerAngleDegrees, float outerAngleDegrees) implements LumenLightShape {
        private static final float MAX_ANGLE = 180.0f;

        public Spot {
            Objects.requireNonNull(direction, "direction");
            if (!(direction.lengthSquared() > 0.0f)) {
                throw new IllegalArgumentException("direction must not be zero");
            }
            if (!(outerAngleDegrees > 0.0f && outerAngleDegrees <= MAX_ANGLE)) {
                throw new IllegalArgumentException("outer angle must be in (0, 180], was " + outerAngleDegrees);
            }
            if (!(innerAngleDegrees >= 0.0f && innerAngleDegrees <= outerAngleDegrees)) {
                throw new IllegalArgumentException("inner angle must be in 0..outer, was " + innerAngleDegrees);
            }
            direction = new Vector3f(direction).normalize();
        }
    }

    record Box(float halfX, float halfY, float halfZ) implements LumenLightShape {
        public Box {
            if (!(halfX >= 0.0f && halfY >= 0.0f && halfZ >= 0.0f)) {
                throw new IllegalArgumentException("box half sizes must not be negative");
            }
        }
    }
}
