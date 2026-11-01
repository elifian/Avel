package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.api.region.AvelRegionView;

public interface AvelRegionHost {
    boolean begin(String owner, AvelRegionView view);

    void end();

    boolean isOpen();
}
