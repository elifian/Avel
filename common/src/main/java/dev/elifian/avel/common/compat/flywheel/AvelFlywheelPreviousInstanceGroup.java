//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

/** Indirect culling group side of {@link AvelFlywheelPreviousInstances}. */
public interface AvelFlywheelPreviousInstanceGroup {
    /** Called before Flywheel's staging flush writes this frame's instances. */
    void avel$keepPreviousInstances();

    /** Called after the staging flush, once {@link AvelFlywheelPreviousInstances#afterIndirectUpload} made its writes visible. */
    void avel$restAddedInstances();
}
