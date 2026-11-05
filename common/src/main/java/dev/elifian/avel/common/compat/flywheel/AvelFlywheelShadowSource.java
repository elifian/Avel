//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import org.joml.Matrix4fc;

/** A Flywheel draw manager that can replay its last submitted draws into the current pass. */
public interface AvelFlywheelShadowSource {
    void avel$drawShadowCasters(Matrix4fc cullViewProjection);
}
