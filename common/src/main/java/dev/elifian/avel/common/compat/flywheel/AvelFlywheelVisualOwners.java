//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import java.util.Set;

public interface AvelFlywheelVisualOwners {
    Set<Object> avel$owners();

    boolean avel$consumeRemoval();
}
