package dev.elifian.chaoslumen.common.runtime.uniform.view;

import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class LumenCameraUniforms {
    private static final double ORIGIN_SHIFT_STEP_BLOCKS = 30000.0;
    private static final double TELEPORT_DISTANCE_BLOCKS = 1000.0;

    private final Vector3d position = new Vector3d();
    private final Vector3d previousPosition = new Vector3d();
    private final Vector3d shiftedPosition = new Vector3d();
    private final Vector3d previousShiftedPosition = new Vector3d();
    private double originShiftX;
    private double originShiftZ;

    public Vector3dc position() {
        return this.position;
    }

    void reset() {
        this.originShiftX = 0.0;
        this.originShiftZ = 0.0;
    }

    public void write(LumenFrameWriter frame, Vec3 cameraPosition, boolean hasHistory) {
        rememberPreviousPosition(cameraPosition, hasHistory);
        this.position.set(cameraPosition.x, cameraPosition.y, cameraPosition.z);
        this.shiftedPosition.set(cameraPosition.x + this.originShiftX, cameraPosition.y,
                cameraPosition.z + this.originShiftZ);
        keepShiftedPositionNearOrigin();
        writeShiftedPositions(frame);
        writeIntegerAndFraction(frame, "cameraPositionInt", "cameraPositionFract", this.position);
        writeIntegerAndFraction(frame, "previousCameraPositionInt", "previousCameraPositionFract",
                this.previousPosition);
        frame.scalar("lumenVelocity", distanceMovedSinceLastFrame());
    }

    private float distanceMovedSinceLastFrame() {
        double movedX = this.position.x - this.previousPosition.x;
        double movedY = this.position.y - this.previousPosition.y;
        double movedZ = this.position.z - this.previousPosition.z;
        return (float) Math.sqrt(movedX * movedX + movedY * movedY + movedZ * movedZ);
    }

    private void rememberPreviousPosition(Vec3 cameraPosition, boolean hasHistory) {
        if (hasHistory) {
            this.previousPosition.set(this.position);
            this.previousShiftedPosition.set(this.shiftedPosition);
            return;
        }
        this.previousPosition.set(cameraPosition.x, cameraPosition.y, cameraPosition.z);
        this.previousShiftedPosition.set(cameraPosition.x + this.originShiftX, cameraPosition.y,
                cameraPosition.z + this.originShiftZ);
    }

    private void keepShiftedPositionNearOrigin() {
        double shiftDeltaX = originShiftFor(this.shiftedPosition.x, this.previousShiftedPosition.x);
        double shiftDeltaZ = originShiftFor(this.shiftedPosition.z, this.previousShiftedPosition.z);
        this.originShiftX += shiftDeltaX;
        this.originShiftZ += shiftDeltaZ;
        this.shiftedPosition.add(shiftDeltaX, 0.0, shiftDeltaZ);
        this.previousShiftedPosition.add(shiftDeltaX, 0.0, shiftDeltaZ);
    }

    private static double originShiftFor(double shiftedCoordinate, double previousShiftedCoordinate) {
        boolean isFarFromOrigin = Math.abs(shiftedCoordinate) > ORIGIN_SHIFT_STEP_BLOCKS;
        boolean hasTeleported = Math.abs(shiftedCoordinate - previousShiftedCoordinate) > TELEPORT_DISTANCE_BLOCKS;
        if (!isFarFromOrigin && !hasTeleported) {
            return 0.0;
        }
        return -(shiftedCoordinate - shiftedCoordinate % ORIGIN_SHIFT_STEP_BLOCKS);
    }

    private void writeShiftedPositions(LumenFrameWriter frame) {
        frame.vec3("cameraPosition", (float) this.shiftedPosition.x, (float) this.shiftedPosition.y,
                (float) this.shiftedPosition.z);
        frame.vec3("previousCameraPosition", (float) this.previousShiftedPosition.x,
                (float) this.previousShiftedPosition.y, (float) this.previousShiftedPosition.z);
    }

    private static void writeIntegerAndFraction(LumenFrameWriter frame, String integerName, String fractionName,
            Vector3dc position) {
        frame.ivec3(integerName, Mth.floor(position.x()), Mth.floor(position.y()), Mth.floor(position.z()));
        frame.vec3(fractionName, fraction(position.x()), fraction(position.y()), fraction(position.z()));
    }

    private static float fraction(double value) {
        return (float) (value - Math.floor(value));
    }
}
