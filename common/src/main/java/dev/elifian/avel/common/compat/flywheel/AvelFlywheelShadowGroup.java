//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

public interface AvelFlywheelShadowGroup {
    void avel$snapshotShadow();

    void avel$cullShadow();

    void avel$applyShadow();

    void avel$drawShadow();
}
