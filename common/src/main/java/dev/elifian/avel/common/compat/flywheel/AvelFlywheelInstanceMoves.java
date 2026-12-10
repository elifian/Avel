//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.engine_room.flywheel.backend.engine.InstanceHandleImpl;
import it.unimi.dsi.fastutil.longs.LongArrayList;

/** Indirect instancer side of {@link AvelFlywheelPreviousInstances}: which instances changed slots since the last frame. */
public interface AvelFlywheelInstanceMoves {
    /** Called on Flywheel's update threads before the instance leaves its slot of this instancer for another one. */
    void avel$recordMove(InstanceHandleImpl<?> handle);

    /** Adds a {@link AvelFlywheelPreviousInstances#copySlots} entry from last frame's global slot to this frame's for every moved instance. */
    void avel$collectMoves(LongArrayList slots);

    /** Adds a {@link AvelFlywheelPreviousInstances#copySlots} entry for the global slot of every instance added since the last frame. */
    void avel$collectAdded(LongArrayList slots);
}
