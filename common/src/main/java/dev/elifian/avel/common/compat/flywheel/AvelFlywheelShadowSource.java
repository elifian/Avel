//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

/** A Flywheel instancing draw manager that can replay its last submitted draws into the current pass. */
public interface AvelFlywheelShadowSource {
    void avel$drawShadowCasters();
}
