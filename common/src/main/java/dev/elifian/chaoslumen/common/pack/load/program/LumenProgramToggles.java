package dev.elifian.chaoslumen.common.pack.load.program;

import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import java.util.Map;

public final class LumenProgramToggles {
    private static final String ENABLED = "true";

    private final Map<String, String> togglesByProgramPath;

    public LumenProgramToggles(LumenPackProperties properties) {
        this.togglesByProgramPath = properties.programToggles();
    }

    boolean isEnabled(LumenDimension dimension, String stem) {
        String toggle = dimensionSpecificToggle(dimension, stem);
        if (toggle == null) {
            toggle = this.togglesByProgramPath.get(stem);
        }
        return toggle == null || toggle.equals(ENABLED);
    }

    private String dimensionSpecificToggle(LumenDimension dimension, String stem) {
        if (dimension.folder().isEmpty()) {
            return null;
        }
        return this.togglesByProgramPath.get(dimension.folder() + "/" + stem);
    }
}
